package peppa.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class PackSearchTest {
    private static PackSearch.Found pack(String name, String mc, long downloads) {
        return new PackSearch.Found(name, null, null, name, null, downloads, mc, List.of());
    }

    @Test
    void filtersAndSortsWhenTheSiteDoesNot() {
        var all = List.of(pack("b", "1.12.2", 5), pack("A", "1.12.2", 1), pack("c", "1.7.10", 9), pack("d", null, -1));
        var byName = PackSearch.local(all, new PackSearch.Query("", "1.12.2", "", "", "name", 0));
        assertEquals(List.of("A", "b"), byName.items().stream().map(PackSearch.Found::name).toList());
        assertFalse(byName.more());
        var byDownloads = PackSearch.local(all, new PackSearch.Query("", "", "", "", "downloads", 0));
        assertEquals("c", byDownloads.items().get(0).name());
        assertEquals(4, byDownloads.items().size());
    }

    @Test
    void newestVersionIsNumericNotAlphabetical() {
        assertEquals("1.21.11", PackSearch.newest(Set.of("1.21.4", "1.21.11", "1.9", "25w14a"), ""));
        assertEquals("1.20.1", PackSearch.newest(Set.of("1.21.4"), "1.20.1"));
        assertNull(PackSearch.newest(Set.of(), null));
    }
}
