package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SessionRulesTest {
    @Test
    public void likeButtons() {
        assertTrue(SessionRules.isLike("ADD_TO_COLLECTION", "Add to Liked Songs"));
        assertTrue(SessionRules.isLike("com.player.THUMBS_UP", null));
        assertTrue(SessionRules.isLike("x", "Mi piace"));
        assertFalse(SessionRules.isLike("THUMBS_DOWN", "Dislike"));
        assertFalse(SessionRules.isLike("x", "Non mi piace"));
        assertFalse(SessionRules.isLike("TOGGLE_SHUFFLE", "Shuffle"));
        assertTrue(SessionRules.isUndoLike("REMOVE_FROM_COLLECTION", null));
        assertFalse(SessionRules.isUndoLike("ADD_TO_COLLECTION", null));
    }

    @Test
    public void repeat() {
        assertTrue(SessionRules.isRepeat("TURN_REPEAT_ALL_ON", null));
        assertFalse(SessionRules.isRepeat("SHUFFLE", null));
        assertEquals(2, SessionRules.nextRepeat(0));
        assertEquals(1, SessionRules.nextRepeat(2));
        assertEquals(0, SessionRules.nextRepeat(1));
    }

    @Test
    public void positionAndTime() {
        assertEquals(15000, SessionRules.position(10000, 1000, 6000, 1f, true, 60000));
        assertEquals(10000, SessionRules.position(10000, 1000, 6000, 1f, false, 60000));
        assertEquals(60000, SessionRules.position(59000, 1000, 6000, 1f, true, 60000));
        assertEquals("01:01", SessionRules.time(61000));
        assertEquals("1:02:03", SessionRules.time(3723000));
    }

    /** Azioni e nomi copiati dal codice di Metrolist (MediaSessionConstants, MusicService, strings.xml). */
    @Test
    public void metrolist() {
        assertEquals(0, SessionRules.likeState("TOGGLE_LIKE", "Add to favorites"));
        assertEquals(1, SessionRules.likeState("TOGGLE_LIKE", "Remove from favorites"));
        assertEquals(0, SessionRules.likeState("TOGGLE_LIKE", "Aggiungi ai preferiti"));
        assertEquals(1, SessionRules.likeState("TOGGLE_LIKE", "Rimuovi dai preferiti"));
        assertFalse(SessionRules.isLike("ADD_TO_TARGET_PLAYLIST", "Add to playlist"));
        assertFalse(SessionRules.isLike("TOGGLE_START_RADIO", "Start radio"));
        assertFalse(SessionRules.isRepeat("TOGGLE_SHUFFLE", "Shuffle"));
        assertTrue(SessionRules.isRepeat("TOGGLE_REPEAT", "x"));
        assertEquals(0, SessionRules.repeatFromLabel("Repeat mode off"));
        assertEquals(1, SessionRules.repeatFromLabel("Repeat current song"));
        assertEquals(2, SessionRules.repeatFromLabel("Repeat queue"));
        assertEquals(0, SessionRules.repeatFromLabel("Ripetizione disattivata"));
        assertEquals(1, SessionRules.repeatFromLabel("Ripeti brano"));
        assertEquals(2, SessionRules.repeatFromLabel("Ripeti coda"));
        assertTrue(SessionRules.isMetrolist("com.metrolist.music"));
    }

    @Test
    public void metrolistIcons() {
        assertEquals(1, SessionRules.metrolistLike("ic_notification_heart", "TOGGLE_LIKE", "Aus Favoriten entfernen"));
        assertEquals(0, SessionRules.metrolistLike("ic_notification_heart_outline", "TOGGLE_LIKE", "Zu Favoriten"));
        assertEquals(0, SessionRules.metrolistLike("favorite_border", "TOGGLE_LIKE", "Mi piace"));
        assertEquals(1, SessionRules.metrolistLike("favorite", "TOGGLE_LIKE", "Rimuovi mi piace"));
        assertEquals(0, SessionRules.metrolistLike("", "TOGGLE_LIKE", "Mi piace"));
        assertEquals(1, SessionRules.metrolistLike("", "TOGGLE_LIKE", "Rimuovi dai preferiti"));
        assertEquals(0, SessionRules.metrolistRepeat("ic_notification_repeat_off", ""));
        assertEquals(1, SessionRules.metrolistRepeat("ic_notification_repeat_one", ""));
        assertEquals(2, SessionRules.metrolistRepeat("ic_notification_repeat", ""));
        assertEquals(0, SessionRules.metrolistRepeat("repeat", ""));
        assertEquals(2, SessionRules.metrolistRepeat("", "Ripeti coda"));
    }
}
