package dev.axonia.identity.api;

import java.util.Set;

import dev.axonia.identity.api.MemberPresence.Presence;
import lombok.experimental.UtilityClass;

/** Everybody is in, except a set of people a test may still change. */
@UtilityClass
public class FixedMemberPresence {

    public static MemberPresence everybodyIn() {

        return outside(Set.of());
    }

    public static MemberPresence outside(Set<String> subjects) {

        return (_, subject) -> subjects.contains(subject) ? Presence.OUT : Presence.IN;
    }
}
