package za.co.oip.companies.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CompanyDirectorRepository extends JpaRepository<CompanyDirector, UUID> {

    List<CompanyDirector> findByCompanyProfileIdOrderByCreatedAtAsc(UUID companyProfileId);

    /** Directors with a stored (encrypted) identity number, for key rotation. */
    Page<CompanyDirector> findByIdNumberEncryptedIsNotNull(Pageable pageable);
}
