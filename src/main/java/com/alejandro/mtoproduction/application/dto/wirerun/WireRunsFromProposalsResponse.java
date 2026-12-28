package com.alejandro.mtoproduction.application.dto.wirerun;

import java.util.List;

/**
 * @param created  los cantones dados de alta
 * @param toReview los propuestos que no: traen un aviso ({@code warning}) y alguien tiene que mirarlos antes
 * @param skipped  las vias que ya tenian algun canton de catenaria, o de las que no sale ninguno: no se tocan
 */
public record WireRunsFromProposalsResponse(List<WireRunResponse> created, List<WireRunProposal> toReview, List<Long> skipped) {
}
