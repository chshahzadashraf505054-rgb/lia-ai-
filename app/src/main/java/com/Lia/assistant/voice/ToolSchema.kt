package com.Lia.assistant.voice

import org.json.JSONArray
import org.json.JSONObject

fun functionDecl(
    name: String,
    description: String,
    params: Map<String, String>,
    required: List<String> = emptyList()
): JSONObject {
    val properties = JSONObject()
    params.forEach { (paramName, paramDesc) ->
        properties.put(
            paramName,
            JSONObject()
                .put("type", "STRING")
                .put("description", paramDesc)
        )
    }

    val parametersObj = JSONObject()
        .put("type", "OBJECT")
        .put("properties", properties)

    if (required.isNotEmpty()) {
        val reqArr = JSONArray()
        required.forEach { reqArr.put(it) }
        parametersObj.put("required", reqArr)
    }

    return JSONObject()
        .put("name", name)
        .put("description", description)
        .put("parameters", parametersObj)
}
