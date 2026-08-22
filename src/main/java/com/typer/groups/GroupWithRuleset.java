package com.typer.groups;

import java.util.UUID;

public record GroupWithRuleset(UUID id, String name, RulesetPoints ruleset) {
}
