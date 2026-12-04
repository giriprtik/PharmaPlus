package np.pharmaplus.catalog.internal;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

interface BarcodeRepository extends Repository<Barcode, Long> {

    /** [code, productId] for each of the given barcodes that already exists. */
    @Query("select b.code, b.pack.product.id from Barcode b where b.code in :codes")
    List<Object[]> owners(@Param("codes") Collection<String> codes);

    /** One round trip: barcode → pack → product (uq_barcode_code makes it a seek). */
    @Query("select b from Barcode b join fetch b.pack p join fetch p.product where b.code = :code")
    Optional<Barcode> findWithPackAndProduct(@Param("code") String code);
}