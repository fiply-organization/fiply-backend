package com.typer.football.internal.client;

public record Paging(Integer current, Integer total) {

    public boolean hasMorePages() {
        return current != null && total != null && current < total;
    }
}
