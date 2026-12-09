package com.example.englishthroughvideo;

import org.junit.Test;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import static org.junit.Assert.*;

public class VideoPracticeOptionsTest {
    @Test public void choicesContainOneAnswerAndNoDuplicateDistractors() {
        List<String> choices = VideoPracticeOptions.build("đúng", Arrays.asList("đúng", "sai A", "sai A", "sai B", "sai C", "sai D"), 123);
        assertEquals(4, choices.size());
        assertEquals(4, new HashSet<>(choices).size());
        assertEquals(1, choices.stream().filter("đúng"::equals).count());
    }

    @Test public void choicesUseOnlyAvailableMeaningsAndAreStableForRotation() {
        List<String> values = Arrays.asList("một", "hai", "hai");
        List<String> first = VideoPracticeOptions.build("một", values, 42);
        assertEquals(2, first.size());
        assertTrue(first.containsAll(Arrays.asList("một", "hai")));
        assertEquals(first, VideoPracticeOptions.build("một", values, 42));
    }
}
