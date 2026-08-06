package br.com.pactosolucoes.recrutamento_api.vacancy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface VacancyRepository extends JpaRepository<VacancyEntity, Long> {

    List<VacancyEntity> findByStatus(VacancyStatus status);

    @Query("""
        SELECT DISTINCT v FROM VacancyEntity v
        JOIN v.requirements r
        WHERE LOWER(r.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
    """)
    List<VacancyEntity> findByRequirementContaining(@Param("keyword") String keyword);

    @Query("""
        SELECT DISTINCT v FROM VacancyEntity v
        JOIN v.requirements r
        WHERE v.status = :status
          AND LOWER(r.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
    """)
    List<VacancyEntity> findByStatusAndRequirementContaining(
            @Param("status") VacancyStatus status,
            @Param("keyword") String keyword);
}
