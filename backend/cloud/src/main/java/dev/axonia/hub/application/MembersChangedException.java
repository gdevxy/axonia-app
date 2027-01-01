package dev.axonia.hub.application;

import java.util.List;

import lombok.Getter;

/** Somebody belongs to the community whom the Owner had not seen when they decided. Carries everybody as of now. */
@Getter
public class MembersChangedException extends RuntimeException {

    private final transient List<CommunityMember> members;

    public MembersChangedException(List<CommunityMember> members) {

        super("Somebody joined in the meantime. Nothing has changed.");
        this.members = List.copyOf(members);
    }
}
