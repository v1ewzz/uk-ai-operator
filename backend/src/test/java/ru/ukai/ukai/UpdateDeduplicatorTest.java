package ru.ukai.ukai;

import org.junit.jupiter.api.Test;
import ru.ukai.ukai.channel.max.UpdateDeduplicator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdateDeduplicatorTest {

    @Test
    void secondDeliveryIsIgnored() {
        UpdateDeduplicator d = new UpdateDeduplicator(10);
        assertTrue(d.firstTime("msg:1"));
        assertFalse(d.firstTime("msg:1"));
        assertTrue(d.firstTime("msg:2"));
    }

    @Test
    void missingKeyAlwaysProcessed() {
        UpdateDeduplicator d = new UpdateDeduplicator(10);
        assertTrue(d.firstTime(null));
        assertTrue(d.firstTime(null));
    }

    @Test
    void oldKeysAreEvictedByCapacity() {
        UpdateDeduplicator d = new UpdateDeduplicator(2);
        d.firstTime("a"); d.firstTime("b"); d.firstTime("c");
        assertTrue(d.firstTime("a")); // вытеснен
    }
}
