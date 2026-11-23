package za.co.fraudrisk;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import za.co.fraudrisk.risk.domain.RuleSetStatus;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RuleSetVersionAdminControllerTest {

    private static final String ENDPOINT =
            "/api/v1/admin/risk-rule-sets";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RuleSetVersionRepository ruleSetVersionRepository;

    @Test
    void createsDraftAndReturnsLocationHeader() throws Exception {

        String requestBody = """
                {
                    "description": "Initial high-value transaction rules"
                }
                """;

        MvcResult result = mockMvc.perform(
                        post(ENDPOINT)
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andReturn();

        JsonNode response = readResponse(result);

        UUID ruleSetVersionId = UUID.fromString(
                response.get("ruleSetVersionId").stringValue()
        );

        assertEquals(
                "DRAFT",
                response.get("status").stringValue()
        );

        assertEquals(
                "Initial high-value transaction rules",
                response.get("description").stringValue()
        );

        assertEquals(
                "risk-admin",
                response.get("createdBy").stringValue()
        );

        assertTrue(response.get("versionNumber").intValue() > 0);
        assertNotNull(response.get("createdAt"));

        RuleSetVersion saved = ruleSetVersionRepository
                .findById(ruleSetVersionId)
                .orElseThrow();

        assertEquals(RuleSetStatus.DRAFT, saved.getStatus());
        assertEquals("risk-admin", saved.getCreatedBy());
    }

    @Test
    void retrievesExistingRuleSetVersion() throws Exception {

        RuleSetVersion ruleSet = createDraft();

        mockMvc.perform(
                        get(ENDPOINT + "/{id}",
                                ruleSet.getRuleSetVersionId())
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertEquals(
                            ruleSet.getRuleSetVersionId().toString(),
                            response.get("ruleSetVersionId").stringValue()
                    );

                    assertEquals(
                            ruleSet.getVersionNumber(),
                            response.get("versionNumber").intValue()
                    );

                    assertEquals(
                            "DRAFT",
                            response.get("status").stringValue()
                    );
                });
    }

    @Test
    void listsRuleSetVersionsWithPagination() throws Exception {

        createDraft();

        MvcResult result = mockMvc.perform(
                        get(ENDPOINT)
                                .param("page", "0")
                                .param("size", "5")
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        MediaType.APPLICATION_JSON
                ))
                .andReturn();

        JsonNode response = readResponse(result);

        assertTrue(response.get("content").isArray());
        assertTrue(response.get("content").size() >= 1);
        assertEquals(0, response.get("page").intValue());
        assertEquals(5, response.get("size").intValue());
    }

    @Test
    void returnsNotFoundForUnknownRuleSetVersion() throws Exception {

        UUID unknownId = UUID.randomUUID();

        mockMvc.perform(
                        get(ENDPOINT + "/{id}", unknownId)
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                )
                .andExpect(status().isNotFound())
                .andExpect(result -> {

                    JsonNode response = readResponse(result);

                    assertEquals(
                            "Rule-set version not found",
                            response.get("title").stringValue()
                    );
                });
    }

    @Test
    void rejectsDescriptionLongerThan2000Characters() throws Exception {

        String description = "A".repeat(2001);

        String requestBody = objectMapper.writeValueAsString(
                java.util.Map.of("description", description)
        );

        mockMvc.perform(
                        post(ENDPOINT)
                                .with(user("risk-admin").roles("RISK_ADMIN"))
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isBadRequest());
    }

    private RuleSetVersion createDraft() {

        int versionNumber = Math.toIntExact(
                ruleSetVersionRepository.nextVersionNumber()
        );

        return ruleSetVersionRepository.saveAndFlush(
                new RuleSetVersion(
                        versionNumber,
                        "Rule-set administration integration test",
                        "TEST"
                )
        );
    }

    private JsonNode readResponse(MvcResult result) throws Exception {

        return objectMapper.readTree(
                result.getResponse().getContentAsString()
        );
    }
}