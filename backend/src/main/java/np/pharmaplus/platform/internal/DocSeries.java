package np.pharmaplus.platform.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.numbering.DocType;
import np.pharmaplus.shared.numbering.NumberPattern;

/** A number series (V013). Company, branch and type never change; the format only while unused (DocSeriesService). */
@Entity
@Table(name = "doc_series")
class DocSeries extends BaseEntity {

    @Column(name = "company_id", nullable = false, updatable = false)
    private Long companyId;

    @Column(name = "branch_id", updatable = false)
    private Long branchId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, updatable = false, length = 30)
    private DocType docType;

    @Column(name = "pattern", nullable = false, length = 40)
    private String pattern;

    @Column(name = "seq_width", nullable = false)
    private Byte seqWidth;                       // TINYINT

    protected DocSeries() {}

    DocSeries(long companyId, Long branchId, DocType docType, NumberPattern format) {
        this.companyId = companyId;
        this.branchId = branchId;
        this.docType = docType;
        changeFormat(format);
    }

    void changeFormat(NumberPattern format) {
        this.pattern = format.pattern();
        this.seqWidth = (byte) format.width();
    }

    NumberPattern format() {
        return NumberPattern.parse(pattern, seqWidth);
    }

    Long getCompanyId() { return companyId; }
    Long getBranchId() { return branchId; }
    DocType getDocType() { return docType; }
    String getPattern() { return pattern; }
    int getSeqWidth() { return seqWidth; }
}