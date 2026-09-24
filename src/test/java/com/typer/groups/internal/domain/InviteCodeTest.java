package com.typer.groups.internal.domain;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class InviteCodeTest {

    @RepeatedTest(20)
    void aCodeIsEightCharactersWithNoSeparatorAndNothingToMisread() {
        assertThat(InviteCode.generate()).matches("[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{8}");
    }

    @Test
    void whatThePlayerTypesAroundTheCodeIsDropped() {
        assertThat(InviteCode.normalize(" 7x3k-9qmf ")).isEqualTo("7X3K9QMF");
        assertThat(InviteCode.normalize("7X3K 9QMF")).isEqualTo("7X3K9QMF");
    }
}
