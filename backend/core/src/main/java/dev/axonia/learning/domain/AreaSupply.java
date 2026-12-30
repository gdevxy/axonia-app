package dev.axonia.learning.domain;

import java.util.List;
import java.util.Map;

import dev.axonia.learning.api.MemberFace;

/** Who a reader can turn to, per canonical area: everyone open to questions, and how many a search would list. */
public record AreaSupply(String readerId, Map<String, List<MemberFace>> open, Map<String, Integer> canBeAsked) {

    /** The members open to questions on the area, the reader left out: nobody asks themselves. */
    List<MemberFace> openTo(String area) {

        return open.getOrDefault(area, List.of()).stream().filter(face -> !face.userId().equals(readerId)).toList();
    }

    int canBeAskedOn(String area) {

        return canBeAsked.getOrDefault(area, 0);
    }
}
