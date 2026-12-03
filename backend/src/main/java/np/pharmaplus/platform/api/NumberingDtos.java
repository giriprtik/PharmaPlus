package np.pharmaplus.platform.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.NumberPattern;

public final class NumberingDtos {

    private NumberingDtos() {}

    /** branchId null = company-wide series. */
    public record CreateSeriesRequest(
            Long branchId,
            @NotNull DocType docType,
            @NotBlank @Size(max = NumberPattern.MAX_PATTERN_LENGTH) String pattern,
            @NotNull @Min(NumberPattern.MIN_WIDTH) @Max(NumberPattern.MAX_WIDTH) Integer seqWidth) {}

    public record UpdateSeriesRequest(
            @NotBlank @Size(max = NumberPattern.MAX_PATTERN_LENGTH) String pattern,
            @NotNull @Min(NumberPattern.MIN_WIDTH) @Max(NumberPattern.MAX_WIDTH) Integer seqWidth,
            @NotNull Integer version) {}

    /**
     * fiscalYear / nextNumber / issuedThisYear: for today's fiscal year. nextNumber is null when the series is full.
     * inUse: a number was issued in any year (pattern and width can no longer change).
     */
    public record SeriesView(Long id, Long companyId, Long branchId, String branchName, DocType docType,
                             String pattern, int seqWidth, String fiscalYear, String nextNumber,
                             long issuedThisYear, boolean inUse, Integer version) {}
}