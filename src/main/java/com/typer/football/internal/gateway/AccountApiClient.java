package com.typer.football.internal.gateway;

import com.typer.football.internal.client.ApiFootballClient;
import com.typer.football.internal.client.dto.status.AccountStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class AccountApiClient {

    private final ApiFootballClient client;

    public Optional<AccountStatus> status() {
        return Optional.ofNullable(client.status());
    }
}
