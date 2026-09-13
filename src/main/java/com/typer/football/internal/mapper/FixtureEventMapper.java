package com.typer.football.internal.mapper;

import com.typer.football.internal.client.dto.fixture.FixtureEventDto;
import com.typer.football.internal.domain.Fixture;
import com.typer.football.internal.domain.FixtureEvent;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
public class FixtureEventMapper {

    public Optional<FixtureEvent> toEntity(FixtureEventDto dto, Fixture fixture) {
        if (dto.team() == null || dto.team().id() == null || dto.type() == null) {
            return Optional.empty();
        }
        Integer minute = dto.time() != null ? dto.time().elapsed() : null;
        return Optional.of(FixtureEvent.fromApi(
                fixture,
                minute != null ? minute : 0,
                dto.time() != null ? dto.time().extra() : null,
                dto.team().id(),
                dto.player() != null ? dto.player().id() : null,
                dto.player() != null ? dto.player().name() : null,
                dto.assist() != null ? dto.assist().id() : null,
                dto.assist() != null ? dto.assist().name() : null,
                dto.type(),
                dto.detail(),
                dto.comments()
        ));
    }
}
