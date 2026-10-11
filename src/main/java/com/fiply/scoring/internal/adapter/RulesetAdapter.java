package com.fiply.scoring.internal.adapter;

import com.fiply.groups.GroupsApi;
import com.fiply.groups.RulesetPoints;
import com.fiply.scoring.internal.port.RulesetPort;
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
