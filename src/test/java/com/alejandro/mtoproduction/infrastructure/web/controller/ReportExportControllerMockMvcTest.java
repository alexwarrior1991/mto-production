package com.alejandro.mtoproduction.infrastructure.web.controller;

import com.alejandro.mtoproduction.application.dto.export.ExportedReport;
import com.alejandro.mtoproduction.application.dto.export.ReportFormat;
import com.alejandro.mtoproduction.application.dto.export.ReportMediaTypes;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;
import com.alejandro.mtoproduction.application.service.ProductionDashboardService;
import com.alejandro.mtoproduction.application.service.ProgressService;
import com.alejandro.mtoproduction.application.service.ReportExportService;
import com.alejandro.mtoproduction.configuration.security.RestAccessDeniedHandler;
import com.alejandro.mtoproduction.configuration.security.RestAuthenticationEntryPoint;
import com.alejandro.mtoproduction.configuration.security.SecurityConfiguration;
import com.alejandro.mtoproduction.configuration.security.SecurityRoles;
import com.alejandro.mtoproduction.infrastructure.web.exception.GlobalExceptionHandler;
import com.alejandro.mtoproduction.support.DashboardSamples;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El panel por HTTP, con la cadena de seguridad real: el JSON que leen las aplicaciones y cada formato con su tipo y su nombre. */
@WebMvcTest(ProgressController.class)
@Import({SecurityConfiguration.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, GlobalExceptionHandler.class})
class ReportExportControllerMockMvcTest {

    private static final String DASHBOARD = ProductionApiPaths.PROGRESS + "/dashboard";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ProgressService progressService;
    @MockitoBean
    private ProductionDashboardService dashboardService;
    @MockitoBean
    private ReportExportService exports;

    @Test
    void theDashboardIsJsonWithItsDatesAsTextAndItsRatiosAsNumbers() throws Exception {
        when(dashboardService.dashboard(8L, null, DashboardSamples.FROM, LocalDate.parse("2026-12-31"))).thenReturn(DashboardSamples.dashboard());

        mockMvc.perform(get(DASHBOARD).param("executionPackageId", "8").param("from", "2026-03-02").param("to", "2026-12-31").with(reader()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(header().doesNotExist("Content-Disposition"))
                .andExpect(jsonPath("$.executionPackageName").value("EP6"))
                .andExpect(jsonPath("$.asOf").value("2026-12-30"))
                .andExpect(jsonPath("$.progress.gap").value(-0.0813))
                .andExpect(jsonPath("$.activities[1].months[0].month").value("2026-03"))
                .andExpect(jsonPath("$.curve[11].ratio").doesNotExist())
                .andExpect(jsonPath("$.situations[3].situation").value("BEHIND"));
        verifyNoInteractions(exports);
    }

    @Test
    void eachFormatIsServedAsItsOwnFile() throws Exception {
        ProductionDashboardResponse dashboard = DashboardSamples.dashboard();
        when(dashboardService.dashboard(null, 52L, null, null)).thenReturn(dashboard);
        when(exports.exportDashboard(dashboard, ReportFormat.XLSX)).thenReturn(file("production-dashboard.xlsx", ReportMediaTypes.XLSX));
        when(exports.exportDashboard(dashboard, ReportFormat.PDF)).thenReturn(file("production-dashboard.pdf", ReportMediaTypes.PDF));

        mockMvc.perform(get(DASHBOARD).param("trackId", "52").param("format", "xlsx").with(reader()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", ReportMediaTypes.XLSX))
                .andExpect(header().string("Content-Length", "4"))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"production-dashboard.xlsx\""));
        mockMvc.perform(get(DASHBOARD).param("trackId", "52").param("format", "PDF").accept("application/json").with(reader()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", ReportMediaTypes.PDF));
    }

    @Test
    void anUnknownFormatIsA400AndNothingIsCalculated() throws Exception {
        mockMvc.perform(get(DASHBOARD).param("format", "csv").with(reader()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VAL-001"));
        mockMvc.perform(get(DASHBOARD).param("format", "pdf").with(jwt().authorities(AuthorityUtils.createAuthorityList("ROLE_" + SecurityRoles.PRODUCTION_WRITE))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(dashboardService, exports);
    }

    private static ExportedReport file(String name, String contentType) {
        return new ExportedReport(name, contentType, "file".getBytes(StandardCharsets.UTF_8));
    }

    private static RequestPostProcessor reader() {
        return jwt().authorities(AuthorityUtils.createAuthorityList("ROLE_" + SecurityRoles.PRODUCTION_READ));
    }
}
