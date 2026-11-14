package za.co.fraudrisk.risk.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import za.co.fraudrisk.risk.domain.RiskOutcome;

@Component
public class RiskScoringPolicy {

    private final int reviewThreshold;
    private final int blockThreshold;

    public RiskScoringPolicy(
            @Value("${fraud-risk.scoring.review-threshold:30}")
            int reviewThreshold,
            @Value("${fraud-risk.scoring.block-threshold:70}")
            int blockThreshold) {

        if (reviewThreshold < 1 || reviewThreshold > 100) {
            throw new IllegalArgumentException(
                    "Review threshold must be between 1 and 100.");
        }

        if (blockThreshold < 1 || blockThreshold > 100) {
            throw new IllegalArgumentException(
                    "Block threshold must be between 1 and 100.");
        }

        if (blockThreshold <= reviewThreshold) {
            throw new IllegalArgumentException(
                    "Block threshold must be greater than review threshold.");
        }

        this.reviewThreshold = reviewThreshold;
        this.blockThreshold = blockThreshold;
    }

    public RiskOutcome determineOutcome(int riskScore) {

        if (riskScore < 0 || riskScore > 100) {
            throw new IllegalArgumentException(
                    "Risk score must be between 0 and 100.");
        }

        if (riskScore >= blockThreshold) {
            return RiskOutcome.BLOCK;
        }

        if (riskScore >= reviewThreshold) {
            return RiskOutcome.REVIEW;
        }

        return RiskOutcome.PASS;
    }

    public int getReviewThreshold() {
        return reviewThreshold;
    }

    public int getBlockThreshold() {
        return blockThreshold;
    }
}
