package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.service.IdempotencyPurgeService;
import com.alejandro.mtoproduction.configuration.idempotency.IdempotencyProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;

@Service
@RequiredArgsConstructor
class IdempotencyPurgeServiceImpl implements IdempotencyPurgeService {

    private final IdempotentRequests requests;
    private final IdempotencyProperties properties;
    private final Clock clock;

    @Override
    public int purge() {
        return requests.purgeBefore(clock.instant().minus(properties.retention()));
    }
}
