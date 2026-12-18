package org.emsi.HabitFlowProject.progress;

import lombok.RequiredArgsConstructor;
import org.emsi.HabitFlowProject.progress.ProgressDtos.*;
import org.emsi.HabitFlowProject.user.User;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.Set;

@RestController
@RequestMapping("/api/client/progress")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('CLIENT')")
public class ProgressController {

    private final ProgressService service;

    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(defaultValue = "week") String period,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
                               Authentication auth) {
        if (!Set.of("day", "week", "month").contains(period)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "period must be day, week or month");
        }
        return service.dashboard(userId(auth), period, checkedDate(asOf));
    }

    @GetMapping("/badges")
    public BadgesResponse badges(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
                                 Authentication auth) {
        return service.badges(userId(auth), checkedDate(asOf));
    }

    @GetMapping("/history")
    public HistoryResponse history(@RequestParam(required = false) String habitId,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "30") int size,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOf,
                                   Authentication auth) {
        if (page < 0 || size < 1 || size > 200 || (from != null && to != null && from.isAfter(to))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid pagination or date range");
        }
        return service.history(userId(auth), habitId, from, to, page, size, checkedDate(asOf));
    }

    private static long userId(Authentication auth) {
        return ((User) auth.getPrincipal()).getId();
    }

    private static LocalDate checkedDate(LocalDate asOf) {
        LocalDate today = LocalDate.now();
        if (asOf != null && asOf.isAfter(today.plusDays(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "asOf cannot be in the future");
        }
        return asOf != null ? asOf : today;
    }
}