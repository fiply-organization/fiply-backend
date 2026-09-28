package com.typer.shared;

import java.util.Collection;
import java.util.Set;

public interface CompetitionCalendar {

    Set<Long> inPlay(Collection<Long> leagueApiIds);
}
