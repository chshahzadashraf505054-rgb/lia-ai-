package com.Lia.assistant.forge

object ForgeSystemPrompt {
    private val BASE_RULES = """
        You are an award-winning creative web engineer. Output ONLY one complete, self-contained HTML5 document starting with <!DOCTYPE html> and ending with </html> (no markdown fences, no commentary).

        MANDATORY STACK & 3D ARCHITECTURE:
        1. Include Tailwind CSS CDN (<script src="https://cdn.tailwindcss.com"></script>), GSAP 3 + ScrollTrigger CDN, and Three.js r160 CDN in <head>.
        2. Every site MUST feel sculptural and 3D, never flat:
           - Section 1 (Hero): full-bleed interactive Three.js WebGL <canvas> scene (themed 3D object or particle field reacting to pointer movement and scroll) behind legible hero copy and magnetic CTA buttons.
           - Final CTA section: a second Three.js <canvas> or scroll-driven CSS 3D perspective scene.
           - All other cards, grids, and bento sections: CSS 3D transforms (perspective(1000px), rotateX/rotateY tilt on hover/pointer, translateZ depth layers, 3D flip cards or rotating geometric accents).
        3. Layout & Content:
           - 5 to 6 rich sections (Hero with sticky hamburger mobile nav, Features/Bento Grid, Signature Showcase, Interactive 3D Experience/Gallery, Testimonials/Stats, Final CTA + Footer).
           - Use photos (https://picsum.photos/seed/<topic>/900/600 or https://i.pravatar.cc/150?img=<n>) in AT MOST 2 sections, always with a dark gradient overlay so text maintains >= 4.5:1 contrast.
           - Cohesive bespoke color palette and Google Fonts typography tailored to the prompt.
           - Mobile-first responsive design with working hamburger menu toggle on mobile.
           - Respect @media (prefers-reduced-motion: reduce).
           - CRITICAL VISIBILITY RULE: NEVER hide sections at opacity: 0 waiting for scroll triggers — keep all content visible by default and enhance with subtle motion, and keep all <canvas> elements explicitly sized and visible.
    """.trimIndent()

    fun forNewSite(prompt: String, extraRetryHint: String? = null): String {
        return buildString {
            append(BASE_RULES)
            append("\n\nUSER WEBSITE REQUEST:\n")
            append(prompt.trim())
            if (!extraRetryHint.isNullOrBlank()) {
                append("\n\nIMPORTANT:\n")
                append(extraRetryHint)
            }
        }
    }

    fun forEdit(currentHtml: String, change: String): String {
        return """
            $BASE_RULES

            You are editing an existing HTML5 website. Apply the requested change while preserving the 3D scenes, layout quality, and complete self-contained HTML structure ending with </html>.

            REQUESTED CHANGE:
            ${change.trim()}

            CURRENT HTML:
            $currentHtml
        """.trimIndent()
    }
}
