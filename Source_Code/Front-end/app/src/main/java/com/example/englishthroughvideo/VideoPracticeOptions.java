package com.example.englishthroughvideo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

final class VideoPracticeOptions {
    private VideoPracticeOptions() { }

    static List<String> build(String correct, List<String> meanings, long seed) {
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String meaning : meanings) {
            if (meaning != null && !meaning.isEmpty() && !meaning.equals(correct)) unique.add(meaning);
        }
        List<String> choices = new ArrayList<>(unique);
        Collections.shuffle(choices, new Random(seed));
        if (choices.size() > 3) choices = new ArrayList<>(choices.subList(0, 3));
        choices.add(correct);
        Collections.shuffle(choices, new Random(seed + 61));
        return choices;
    }
}
