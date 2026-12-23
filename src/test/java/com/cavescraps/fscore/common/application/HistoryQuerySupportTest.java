package com.cavescraps.fscore.common.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class HistoryQuerySupportTest {

    @Test
    void createsNewestFirstPageAndRejectsOutOfRangePageSizes() {
        var pageable = HistoryQuerySupport.pageable(2, 25, "createdAt");

        assertEquals(2, pageable.getPageNumber());
        assertEquals(25, pageable.getPageSize());
        assertEquals(Sort.Direction.DESC, pageable.getSort().getOrderFor("createdAt").getDirection());
        assertThrows(
                ResponseStatusException.class,
                () -> HistoryQuerySupport.pageable(0, HistoryQuerySupport.MAX_PAGE_SIZE + 1, "createdAt")
        );
    }

    @Test
    void rejectsReversedDateRanges() {
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> HistoryQuerySupport.validateDateRange(
                        Instant.parse("2026-02-01T00:00:00Z"),
                        Instant.parse("2026-01-01T00:00:00Z"))
        );

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatusCode());
    }
}
