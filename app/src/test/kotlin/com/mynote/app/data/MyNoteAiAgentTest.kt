package com.mynote.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MyNoteAiAgentTest {

  @Test
  fun parseAgentResponseDecodesFunctionCallsAndText() {
    val sampleJson = """
      {
        "candidates": [
          {
            "content": {
              "parts": [
                { "text": "赤いペンに変えて表を追加します。" },
                { "functionCall": { "name": "set_pen_color", "args": { "hex_color": "#E11D48" } } },
                { "functionCall": { "name": "create_table", "args": { "rows": 4, "cols": 3 } } },
                { "functionCall": { "name": "delete_current_page", "args": {} } }
              ]
            }
          }
        ]
      }
    """.trimIndent()

    val res = MyNoteAiAgent.parseAgentResponse(sampleJson)
    assertEquals("赤いペンに変えて表を追加します。", res.replyText)
    assertEquals(3, res.actions.size)
    assertEquals(AgentAction.SetPenColor(0xFFE11D48L), res.actions[0])
    assertEquals(AgentAction.CreateTable(rows = 4, cols = 3), res.actions[1])
    assertTrue(res.actions[2] is AgentAction.DeleteCurrentPage)
  }
}
