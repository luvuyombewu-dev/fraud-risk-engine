package za.co.fraudrisk.risk.application;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.risk.api.CreateRuleSetVersionRequest;
import za.co.fraudrisk.risk.api.RuleSetVersionResponse;
import za.co.fraudrisk.risk.domain.RuleSetVersion;
import za.co.fraudrisk.risk.infrastructure.RuleSetVersionRepository;

@Service
public class RuleSetVersionAdminService {

    private final RuleSetVersionRepository ruleSetVersionRepository;

    public RuleSetVersionAdminService(
            RuleSetVersionRepository ruleSetVersionRepository) {

        this.ruleSetVersionRepository = ruleSetVersionRepository;
    }

    @Transactional
    public RuleSetVersionResponse createDraft(
            CreateRuleSetVersionRequest request,
            String createdBy) {

        Long nextVersion = ruleSetVersionRepository.nextVersionNumber();

        if (nextVersion == null
                || nextVersion < 1
                || nextVersion > Integer.MAX_VALUE) {

            throw new IllegalStateException(
                    "No more rule-set version numbers are available."
            );
        }

        String description = normalizeDescription(request.description());

        RuleSetVersion ruleSet = new RuleSetVersion(
                nextVersion.intValue(),
                description,
                createdBy
        );

        RuleSetVersion savedRuleSet =
                ruleSetVersionRepository.saveAndFlush(ruleSet);

        return RuleSetVersionResponse.from(savedRuleSet);
    }

    @Transactional(readOnly = true)
    public RuleSetVersionResponse getVersion(UUID ruleSetVersionId) {

        return RuleSetVersionResponse.from(
                findRuleSetVersion(ruleSetVersionId)
        );
    }

    @Transactional(readOnly = true)
    public Page<RuleSetVersionResponse> listVersions(Pageable pageable) {

        return ruleSetVersionRepository
                .findAll(pageable)
                .map(RuleSetVersionResponse::from);
    }

    private RuleSetVersion findRuleSetVersion(UUID ruleSetVersionId) {

        return ruleSetVersionRepository.findById(ruleSetVersionId)
                .orElseThrow(
                        () -> new RuleSetVersionNotFoundException(
                                ruleSetVersionId
                        )
                );
    }

    private String normalizeDescription(String description) {

        if (description == null) {
            return null;
        }

        String normalized = description.strip();

        return normalized.isEmpty() ? null : normalized;
    }
}