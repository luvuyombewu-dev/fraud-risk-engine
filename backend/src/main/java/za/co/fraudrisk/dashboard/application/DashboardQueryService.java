package za.co.fraudrisk.dashboard.application;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import za.co.fraudrisk.customer.infrastructure.CustomerRepository;
import za.co.fraudrisk.dashboard.api.DashboardSummaryResponse;
import za.co.fraudrisk.investigation.domain.InvestigationCaseStatus;
import za.co.fraudrisk.investigation.infrastructure.InvestigationCaseRepository;
import za.co.fraudrisk.replay.infrastructure.ReplayRunRepository;
import za.co.fraudrisk.risk.domain.RiskOutcome;
import za.co.fraudrisk.risk.infrastructure.RiskDecisionRepository;
import za.co.fraudrisk.transaction.domain.TransactionStatus;
import za.co.fraudrisk.transaction.infrastructure.TransactionRepository;

@Service
public class DashboardQueryService {

    private final CustomerRepository customerRepository;
    private final TransactionRepository transactionRepository;
    private final RiskDecisionRepository riskDecisionRepository;
    private final InvestigationCaseRepository investigationCaseRepository;
    private final ReplayRunRepository replayRunRepository;

    public DashboardQueryService(
            CustomerRepository customerRepository,
            TransactionRepository transactionRepository,
            RiskDecisionRepository riskDecisionRepository,
            InvestigationCaseRepository investigationCaseRepository,
            ReplayRunRepository replayRunRepository) {
        this.customerRepository = customerRepository;
        this.transactionRepository = transactionRepository;
        this.riskDecisionRepository = riskDecisionRepository;
        this.investigationCaseRepository = investigationCaseRepository;
        this.replayRunRepository = replayRunRepository;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary() {
        return new DashboardSummaryResponse(
                customerRepository.count(),
                transactionRepository.count(),
                transactionRepository.countByStatus(TransactionStatus.RECEIVED),
                transactionRepository.countByStatus(TransactionStatus.EVALUATED),
                transactionRepository.countByStatus(TransactionStatus.FAILED),
                riskDecisionRepository.count(),
                riskDecisionRepository.countByOutcome(RiskOutcome.PASS),
                riskDecisionRepository.countByOutcome(RiskOutcome.REVIEW),
                riskDecisionRepository.countByOutcome(RiskOutcome.BLOCK),
                riskDecisionRepository.findAverageRiskScore(),
                investigationCaseRepository.countByStatus(InvestigationCaseStatus.OPEN),
                investigationCaseRepository.countByStatus(InvestigationCaseStatus.IN_PROGRESS),
                investigationCaseRepository.countByStatus(InvestigationCaseStatus.RESOLVED),
                replayRunRepository.count(),
                replayRunRepository.countByStatus("RUNNING"),
                replayRunRepository.countByStatus("COMPLETED"),
                Instant.now());
    }
}
