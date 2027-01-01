package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.messaging.IncomingEvent;
import com.alejandro.mtoproduction.application.dto.messaging.IncomingEventContext;
import com.alejandro.mtoproduction.application.service.IncomingEventHandler;
import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.MasterDataRabbitMqNames;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.InfrastructureNameRepository.Kind;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** De un paquete de ejecucion solo se guarda su nombre, que es lo que se imprime. Un borrado no lo quita. */
@Component
@RequiredArgsConstructor
class ExecutionPackageMasterDataHandler implements IncomingEventHandler {

    static final String EXECUTION_PACKAGE = "execution-package";

    private final InfrastructureNameSynchronizer names;

    @Override
    public String sourceService() {
        return MasterDataRabbitMqNames.CONFIGURATION_SOURCE_SERVICE;
    }

    @Override
    public String entityName() {
        return EXECUTION_PACKAGE;
    }

    @Override
    @Transactional
    public void handle(IncomingEvent event, IncomingEventContext context) {
        if (MasterDataHandlers.isKnown(event) && !MasterDataHandlers.isDeleted(event)) {
            names.synchronize(Kind.EXECUTION_PACKAGE, event, context);
        }
    }
}
