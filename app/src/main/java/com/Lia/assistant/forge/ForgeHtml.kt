package com.Lia.assistant.forge

object ForgeHtml {
    private const val SAFETY_NET_MARKER = "data-lia-safety-net=\"1\""

    fun stripFences(raw: String): String {
        var s = raw.trim()
        if (s.startsWith("```")) {
            val firstNewline = s.indexOf('\n')
            s = if (firstNewline >= 0) s.substring(firstNewline + 1) else s.removePrefix("```html").removePrefix("```")
        }
        if (s.endsWith("```")) {
            s = s.substring(0, s.length - 3)
        }
        return s.trim()
    }

    fun looksLikeHtml(raw: String): Boolean {
        val lower = raw.trim().lowercase()
        if (lower.isEmpty()) return false
        return lower.contains("<!doctype html") ||
            lower.contains("<html") ||
            (lower.contains("<body") && (lower.contains("<div") || lower.contains("<section") || lower.contains("<main")))
    }

    fun hasClosingHtml(raw: String): Boolean {
        return raw.trimEnd().lowercase().endsWith("</html>") ||
            raw.lowercase().contains("</html>")
    }

    fun repairTruncated(raw: String): String {
        var s = stripFences(raw)
        val lower = s.lowercase()
        val lastScriptOpen = lower.lastIndexOf("<script")
        val lastScriptClose = lower.lastIndexOf("</script>")
        if (lastScriptOpen > lastScriptClose) {
            s += "\n</script>"
        }
        val lower2 = s.lowercase()
        val lastStyleOpen = lower2.lastIndexOf("<style")
        val lastStyleClose = lower2.lastIndexOf("</style>")
        if (lastStyleOpen > lastStyleClose) {
            s += "\n</style>"
        }
        if (!s.lowercase().contains("</body>")) {
            s += "\n</body>"
        }
        if (!s.lowercase().contains("</html>")) {
            s += "\n</html>"
        }
        return s
    }

    fun withSafetyNet(html: String): String {
        if (html.contains(SAFETY_NET_MARKER)) return html
        val script = """
            <script $SAFETY_NET_MARKER>
            (function(){
              setTimeout(function(){
                var vh = window.innerHeight || 800;
                var els = document.querySelectorAll('section,header,main,footer,article,div,h1,h2,h3,p,a,button');
                for (var i = 0; i < els.length; i++) {
                  var el = els[i];
                  if (!el || el.tagName === 'CANVAS') continue;
                  if (el.getAttribute('aria-hidden') === 'true') continue;
                  var cs = window.getComputedStyle(el);
                  if (cs.position === 'fixed' || cs.pointerEvents === 'none') continue;
                  var rect = el.getBoundingClientRect();
                  if (rect.top < vh * 1.1 && parseFloat(cs.opacity) < 0.05) {
                    el.style.transition = 'opacity 0.5s ease, transform 0.5s ease';
                    el.style.opacity = '1';
                    if (cs.transform && cs.transform !== 'none') el.style.transform = 'none';
                  }
                }
              }, 1400);
            })();
            </script>
        """.trimIndent()

        val bodyCloseIdx = html.lastIndexOf("</body>", ignoreCase = true)
        return if (bodyCloseIdx >= 0) {
            html.substring(0, bodyCloseIdx) + "\n" + script + "\n" + html.substring(bodyCloseIdx)
        } else {
            html + "\n" + script
        }
    }
}
