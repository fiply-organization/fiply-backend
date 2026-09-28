package com.typer.groups.internal.adapter;

import com.typer.groups.internal.domain.GroupMemberRepository;
import com.typer.shared.LedGroups;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupsLeadership implements LedGroups {

    private final GroupMemberRepository memberRepository;

    @Override
    @Transactional(readOnly = true)
    public List<LedGroup> ledWithOthers(UUID userId) {
        return memberRepository.findLedWithOthers(userId).stream()
                .map(group -> new LedGroup(group.getId(), group.getName()))
                .toList();
    }
}
