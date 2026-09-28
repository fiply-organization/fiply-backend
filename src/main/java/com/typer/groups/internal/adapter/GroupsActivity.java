package com.typer.groups.internal.adapter;

import com.typer.groups.internal.domain.GroupMemberRepository;
import com.typer.shared.PlayerActivity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
@RequiredArgsConstructor
class GroupsActivity implements PlayerActivity {

    private final GroupMemberRepository memberRepository;

    @Override
    public boolean hasActivity(UUID userId) {
        return memberRepository.existsByUserId(userId);
    }
}
