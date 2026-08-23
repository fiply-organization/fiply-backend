package com.typer.scoring.internal.adapter;

import com.typer.groups.GroupsApi;
import com.typer.groups.RulesetPoints;
import com.typer.scoring.internal.port.RulesetPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class RulesetAdapter implements RulesetPort {

    private final GroupsApi groupsApi;

    @Override
    public RulesetPoints defaultRuleset() {
        return groupsApi.defaultRuleset();
    }
}
