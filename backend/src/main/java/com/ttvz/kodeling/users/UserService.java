package com.ttvz.kodeling.users;

import com.ttvz.kodeling.common.exception.BadRequestException;
import com.ttvz.kodeling.common.exception.TimeZoneChangeConflictException;
import com.ttvz.kodeling.users.dto.MeResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Duration TIME_ZONE_CHANGE_INTERVAL =
        Duration.ofDays(7);

    private final UserRepository userRepository;
    private final UserStreakRepository userStreakRepository;

    public UserService(
        UserRepository userRepository,
        UserStreakRepository userStreakRepository
    ) {
        this.userRepository = userRepository;
        this.userStreakRepository = userStreakRepository;
    }

    @Transactional(readOnly = true)
    public MeResponse getMe(UUID userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalStateException(
                "Authenticated user not found"
            ));

        UserStreak streak = userStreakRepository.findById(userId)
            .orElseThrow(() -> new IllegalStateException(
                "User streak not found"
            ));

        return new MeResponse(
            user.getId(),
            user.getEmail(),
            user.getDisplayName(),
            user.getRole(),
            user.getTimeZone(),
            user.isMustChangePassword(),
            user.getXp(),
            user.getLevel(),
            streak.getCurrentStreak(),
            user.getCreatedAt()
        );
    }

    @Transactional
    public MeResponse updateTimeZone(UUID userId, String timeZone) {
        if (timeZone == null || !ZoneId.getAvailableZoneIds().contains(timeZone)) {
            throw new BadRequestException("Invalid time zone");
        }

        User user = userRepository.findLockedById(userId)
            .orElseThrow(() -> new IllegalStateException(
                "Authenticated user not found"
            ));

        if (user.getTimeZone().equals(timeZone)) {
            return getMe(userId);
        }

        Instant now = Instant.now();
        Instant lastChangedAt = user.getTimeZoneChangedAt();

        if (lastChangedAt != null
            && now.isBefore(lastChangedAt.plus(TIME_ZONE_CHANGE_INTERVAL))) {
            throw new TimeZoneChangeConflictException(
                "Time zone can only be changed once every 7 days"
            );
        }

        boolean firstChange = "UTC".equals(user.getTimeZone())
            && lastChangedAt == null;
        user.changeTimeZone(timeZone, firstChange ? null : now);

        return getMe(userId);
    }
}
