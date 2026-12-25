package ir.promptmate.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class HistorySearchTest {

    private static SettingsStore.HistoryItem item(String id, String request, String prompt, boolean favorite) {
        SettingsStore.HistoryItem h = new SettingsStore.HistoryItem();
        h.id = id;
        h.request = request;
        h.prompt = prompt;
        h.provider = "OpenRouter";
        h.model = "openrouter/free";
        h.favorite = favorite;
        return h;
    }

    private static List<SettingsStore.HistoryItem> sample() {
        return new ArrayList<>(Arrays.asList(
                item("1", "یک ایمیل رسمی به مدیر بنویس", "نقش: نویسنده ایمیل", true),
                item("2", "برنامه‌نویسی اندروید را توضیح بده", "نقش: مدرس اندروید", false),
                item("3", "کپشن اینستاگرام", "نقش: کپی‌رایتر", true)
        ));
    }

    @Test
    public void emptyQuery_returnsEverything() {
        assertEquals(3, HistorySearch.filter(sample(), "", false).size());
        assertEquals(3, HistorySearch.filter(sample(), "   ", false).size());
        assertEquals(3, HistorySearch.filter(sample(), null, false).size());
    }

    @Test
    public void query_matchesRequestAndPromptWords() {
        assertEquals(1, HistorySearch.filter(sample(), "ایمیل", false).size());
        assertEquals(1, HistorySearch.filter(sample(), "کپی‌رایتر", false).size()); // only in the prompt
        assertEquals(1, HistorySearch.filter(sample(), "ایمیل مدیر", false).size());
        assertEquals(0, HistorySearch.filter(sample(), "ایمیل اینستاگرام", false).size());
        assertEquals(0, HistorySearch.filter(sample(), "قهوه", false).size());
    }

    @Test
    public void query_ignoresArabicLetterVariantsAndHalfSpace() {
        // Arabic yeh (ي) in the query finds Persian yeh (ی) in the data.
        assertEquals(1, HistorySearch.filter(sample(), "ايميل", false).size());
        // Half-space in data, space in query: both normalise to two words.
        assertEquals(1, HistorySearch.filter(sample(), "برنامه نویسی", false).size());
        assertEquals(1, HistorySearch.filter(sample(), "برنامه‌نویسی", false).size());
    }

    @Test
    public void favoritesFilter_keepsOnlyStarredItems() {
        List<SettingsStore.HistoryItem> fav = HistorySearch.filter(sample(), "", true);
        assertEquals(2, fav.size());
        assertEquals("1", fav.get(0).id);
        assertEquals("3", fav.get(1).id);
        assertEquals(1, HistorySearch.filter(sample(), "ایمیل", true).size());
        assertEquals(0, HistorySearch.filter(sample(), "اندروید", true).size());
    }

    @Test
    public void matches_isNullSafe() {
        assertFalse(HistorySearch.matches(null, "x"));
        assertTrue(HistorySearch.matches(item("1", null, null, false), ""));
        assertEquals(0, HistorySearch.filter(null, "x", false).size());
    }
}
