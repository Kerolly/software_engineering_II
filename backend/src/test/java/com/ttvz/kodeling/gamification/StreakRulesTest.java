package com.ttvz.kodeling.gamification;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class StreakRulesTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 1);

    @Test
    void growsResetsAndUsesAFreezeOnlyForOneMissedDay() {
        assertThat(accept(0, null, false)).isEqualTo(new StreakRules.Step(1, TODAY, null));
        assertThat(accept(4, TODAY, false)).isEqualTo(new StreakRules.Step(4, TODAY, null));
        assertThat(accept(4, TODAY.minusDays(1), true)).isEqualTo(new StreakRules.Step(5, TODAY, null));
        assertThat(accept(4, TODAY.minusDays(2), true))
            .isEqualTo(new StreakRules.Step(5, TODAY, TODAY.minusDays(1)));
        assertThat(accept(4, TODAY.minusDays(2), false)).isEqualTo(new StreakRules.Step(1, TODAY, null));
        assertThat(accept(4, TODAY.minusDays(3), true)).isEqualTo(new StreakRules.Step(1, TODAY, null));
        // The time zone moved west after a solve.
        assertThat(accept(4, TODAY.plusDays(1), false))
            .isEqualTo(new StreakRules.Step(4, TODAY.plusDays(1), null));
    }

    @Test
    void showsZeroOnceTheStreakCannotBeContinued() {
        assertThat(StreakRules.current(3, TODAY.minusDays(1), false, TODAY)).isEqualTo(3);
        assertThat(StreakRules.current(3, TODAY.minusDays(2), true, TODAY)).isEqualTo(3);
        assertThat(StreakRules.current(3, TODAY.minusDays(2), false, TODAY)).isZero();
        assertThat(StreakRules.current(3, TODAY.minusDays(3), true, TODAY)).isZero();
        assertThat(StreakRules.current(0, null, false, TODAY)).isZero();
    }

    private static StreakRules.Step accept(int current, LocalDate last, boolean freeze) {
        return StreakRules.accept(current, last, freeze, TODAY);
    }
}
