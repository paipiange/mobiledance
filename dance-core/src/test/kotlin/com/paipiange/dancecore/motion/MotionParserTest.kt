package com.paipiange.dancecore.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionParserTest {

    private fun validJson(frames: String = """
        {"t":0.0,"joints":{"nose":[0.5,0.12,1.0],"neck":[0.5,0.2,1.0],"root":[0.5,0.4,1.0],"lsho":[0.445,0.235,1.0],"rsho":[0.555,0.235,1.0],"lelb":[0.4,0.32,1.0],"relb":[0.6,0.32,1.0],"lwri":[0.41,0.41,1.0],"rwri":[0.59,0.41,1.0],"lhip":[0.475,0.42,1.0],"rhip":[0.525,0.42,1.0],"lkne":[0.465,0.575,1.0],"rkne":[0.535,0.575,1.0],"lank":[0.455,0.735,1.0],"rank":[0.545,0.735,1.0]}},
        {"t":1.0,"joints":{"nose":[0.5,0.12,1.0],"neck":[0.5,0.2,1.0],"root":[0.5,0.4,1.0],"lsho":[0.445,0.235,1.0],"rsho":[0.555,0.235,1.0],"lelb":[0.4,0.32,1.0],"relb":[0.6,0.32,1.0],"lwri":[0.41,0.41,1.0],"rwri":[0.59,0.41,1.0],"lhip":[0.475,0.42,1.0],"rhip":[0.525,0.42,1.0],"lkne":[0.465,0.575,1.0],"rkne":[0.535,0.575,1.0],"lank":[0.455,0.735,1.0],"rank":[0.545,0.735,1.0]}}
    """.trimIndent()): String = """
        {"schemaVersion":1,"id":"t","name":"测试","durationSec":1.0,
         "coordinateSystem":"top_left_normalized","referenceBpm":120,"loop":true,
         "hasBall":false,"frames":[$frames]}
    """.trimIndent()

    @Test
    fun parsesValidClip() {
        val clip = MotionParser.parse(validJson())
        assertEquals("t", clip.id)
        assertEquals(1.0f, clip.durationSec, 1e-6f)
        assertEquals(2, clip.frames.size)
        assertEquals(0.0f, clip.frames[0].t, 1e-6f)
        assertTrue(clip.bounds.isValid())
    }

    @Test
    fun rejectsWrongSchema() {
        val text = validJson().replace("\"schemaVersion\":1", "\"schemaVersion\":9")
        assertThrows(MotionParseException::class.java) { MotionParser.parse(text) }
    }

    @Test
    fun rejectsNonMonotonicTime() {
        val text = validJson().replace("\"t\":1.0", "\"t\":0.0")
        assertThrows(MotionParseException::class.java) { MotionParser.parse(text) }
    }

    @Test
    fun rejectsFirstFrameNotZero() {
        val text = validJson().replace("\"t\":0.0", "\"t\":0.5")
        assertThrows(MotionParseException::class.java) { MotionParser.parse(text) }
    }

    @Test
    fun rejectsNan() {
        val text = validJson().replace("\"t\":1.0", "\"t\":NaN")
        assertThrows(MotionParseException::class.java) { MotionParser.parse(text) }
    }

    @Test
    fun rejectsMissingRequiredJointInFirstFrame() {
        val text = validJson().replace("\"rank\":[0.545,0.735,1.0]", "\"rank\":[0.545,0.735,1.0],\"x\":[0,0]")
        // 上面故意保留 rank；换成删除一个必需关节
        val text2 = validJson().replace(",\"rank\":[0.545,0.735,1.0]", "")
        assertThrows(MotionParseException::class.java) { MotionParser.parse(text2) }
    }

    @Test
    fun rejectsBadBallFields() {
        val withBall = validJson().replace("\"hasBall\":false", "\"hasBall\":true")
        assertThrows(MotionParseException::class.java) { MotionParser.parse(withBall) }
        val badBall = validJson().replace("\"hasBall\":false", "\"hasBall\":false")
            .replace("}]}", "}],\"ball\":[0.5,0.5,0.05]}]}").replace(",\"ball\":[0.5,0.5,0.05]}]}", "]}]}")
        // 简化：直接构造球字段非法的 JSON
        val bad = """
            {"schemaVersion":1,"id":"t","name":"测试","durationSec":1.0,
             "coordinateSystem":"top_left_normalized","referenceBpm":120,"loop":true,
             "hasBall":false,"frames":[
             {"t":0.0,"joints":{"nose":[0.5,0.12,1.0],"neck":[0.5,0.2,1.0],"root":[0.5,0.4,1.0],"lsho":[0.445,0.235,1.0],"rsho":[0.555,0.235,1.0],"lelb":[0.4,0.32,1.0],"relb":[0.6,0.32,1.0],"lwri":[0.41,0.41,1.0],"rwri":[0.59,0.41,1.0],"lhip":[0.475,0.42,1.0],"rhip":[0.525,0.42,1.0],"lkne":[0.465,0.575,1.0],"rkne":[0.535,0.575,1.0],"lank":[0.455,0.735,1.0],"rank":[0.545,0.735,1.0]},"ball":[0.5,0.5]},
             {"t":1.0,"joints":{"nose":[0.5,0.12,1.0],"neck":[0.5,0.2,1.0],"root":[0.5,0.4,1.0],"lsho":[0.445,0.235,1.0],"rsho":[0.555,0.235,1.0],"lelb":[0.4,0.32,1.0],"relb":[0.6,0.32,1.0],"lwri":[0.41,0.41,1.0],"rwri":[0.59,0.41,1.0],"lhip":[0.475,0.42,1.0],"rhip":[0.525,0.42,1.0],"lkne":[0.465,0.575,1.0],"rkne":[0.535,0.575,1.0],"lank":[0.455,0.735,1.0],"rank":[0.545,0.735,1.0]},"ball":[0.5,0.5,0.05,1.0]}
             ]}
        """.trimIndent()
        assertThrows(MotionParseException::class.java) { MotionParser.parse(bad) }
    }

    @Test
    fun rejectsTooFewFrames() {
        val one = """
            {"schemaVersion":1,"id":"t","name":"测试","durationSec":1.0,
             "coordinateSystem":"top_left_normalized","referenceBpm":120,"loop":true,
             "hasBall":false,"frames":[
             {"t":0.0,"joints":{"nose":[0.5,0.12,1.0],"neck":[0.5,0.2,1.0],"root":[0.5,0.4,1.0],"lsho":[0.445,0.235,1.0],"rsho":[0.555,0.235,1.0],"lelb":[0.4,0.32,1.0],"relb":[0.6,0.32,1.0],"lwri":[0.41,0.41,1.0],"rwri":[0.59,0.41,1.0],"lhip":[0.475,0.42,1.0],"rhip":[0.525,0.42,1.0],"lkne":[0.465,0.575,1.0],"rkne":[0.535,0.575,1.0],"lank":[0.455,0.735,1.0],"rank":[0.545,0.735,1.0]}}
             ]}
        """.trimIndent()
        assertThrows(MotionParseException::class.java) { MotionParser.parse(one) }
    }

    @Test
    fun flipsBottomLeftCoordinates() {
        val text = validJson().replace("top_left_normalized", "bottom_left_normalized")
        val clip = MotionParser.parse(text)
        // bottom-left 的 nose y=0.12 → top-left y=0.88
        assertEquals(0.88f, clip.frames[0].joints[com.paipiange.dancecore.model.Joint.NOSE]!!.y, 1e-4f)
    }

    @Test
    fun rejectsFrameBeyondDuration() {
        val text = validJson().replace("\"durationSec\":1.0", "\"durationSec\":0.5")
        assertThrows(MotionParseException::class.java) { MotionParser.parse(text) }
    }
}
