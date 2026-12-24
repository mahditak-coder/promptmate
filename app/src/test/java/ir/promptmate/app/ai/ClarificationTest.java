package ir.promptmate.app.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ClarificationTest {

    @Test
    public void parse_readsPlainJsonQuestionsAndOptions() {
        String raw = "{\"needMore\":true,\"questions\":[{\"q\":\"مخاطب کیست؟\",\"options\":[\"مدیران\",\"دانشجوها\",\"همه\"]},{\"q\":\"لحن چگونه باشد؟\",\"options\":[\"رسمی\",\"دوستانه\"]}]}";
        Clarification c = Clarification.parse(raw);
        assertTrue(c.needMore());
        assertEquals(2, c.questions.size());
        assertEquals("مخاطب کیست؟", c.questions.get(0).text);
        assertEquals(3, c.questions.get(0).options.size());
        assertEquals("مدیران", c.questions.get(0).options.get(0));
        assertEquals("رسمی", c.questions.get(1).options.get(0));
    }

    @Test
    public void parse_toleratesCodeFencesPreambleAndAlternateKeys() {
        String raw = "Sure, here you go:\n```json\n{\"needMore\": true, \"questions\": [{\"question\": \"کدام پلتفرم؟\", \"choices\": [{\"label\": \"اینستاگرام\"}, {\"text\": \"تلگرام\"}]}]}\n```\n";
        Clarification c = Clarification.parse(raw);
        assertTrue(c.needMore());
        assertEquals(1, c.questions.size());
        assertEquals("کدام پلتفرم؟", c.questions.get(0).text);
        assertEquals("اینستاگرام", c.questions.get(0).options.get(0));
        assertEquals("تلگرام", c.questions.get(0).options.get(1));
    }

    @Test
    public void parse_limitsQuestionsAndOptions() {
        StringBuilder sb = new StringBuilder("{\"needMore\":true,\"questions\":[");
        for (int i = 0; i < 6; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"q\":\"سؤال ").append(i).append("؟\",\"options\":[\"الف\",\"ب\",\"پ\",\"ت\",\"ث\",\"ج\"]}");
        }
        sb.append("]}");
        Clarification c = Clarification.parse(sb.toString());
        assertEquals(Clarification.MAX_QUESTIONS, c.questions.size());
        assertEquals(Clarification.MAX_OPTIONS, c.questions.get(0).options.size());
    }

    @Test
    public void parse_dropsWeakQuestionsAndDuplicates() {
        String raw = "{\"needMore\":true,\"questions\":["
                + "{\"q\":\"سؤال بی‌گزینه؟\",\"options\":[\"فقط یکی\"]},"
                + "{\"q\":\"\",\"options\":[\"الف\",\"ب\"]},"
                + "{\"q\":\"سؤال خوب؟\",\"options\":[\"الف\",\"الف\",\"  ب  \",\"\"]}"
                + "]}";
        Clarification c = Clarification.parse(raw);
        assertTrue(c.needMore());
        assertEquals(1, c.questions.size());
        assertEquals("سؤال خوب؟", c.questions.get(0).text);
        assertEquals(2, c.questions.get(0).options.size());
        assertEquals("ب", c.questions.get(0).options.get(1));
    }

    @Test
    public void parse_clearRequestOrBrokenReplyMeansNoQuestions() {
        assertFalse(Clarification.parse("{\"needMore\": false}").needMore());
        assertFalse(Clarification.parse("{\"needMore\": true, \"questions\": []}").needMore());
        assertFalse(Clarification.parse("I think the request is clear.").needMore());
        assertFalse(Clarification.parse("{broken json").needMore());
        assertFalse(Clarification.parse("").needMore());
        assertFalse(Clarification.parse(null).needMore());
    }
}
