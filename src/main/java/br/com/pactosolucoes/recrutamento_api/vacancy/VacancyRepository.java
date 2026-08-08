package br.com.pactosolucoes.recrutamento_api.vacancy;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface VacancyRepository extends JpaRepository<VacancyEntity, Long> {

    List<VacancyEntity> findByStatus(VacancyStatus status);

    @Query("""
        SELECT DISTINCT v FROM VacancyEntity v
        LEFT JOIN v.requirements r
        WHERE LOWER(v.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
           OR LOWER(v.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
           OR LOWER(r.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
    """)
    List<VacancyEntity> searchByKeyword(@Param("keyword") String keyword);

    @Query("""
        SELECT DISTINCT v FROM VacancyEntity v
        LEFT JOIN v.requirements r
        WHERE v.status = :status
          AND (LOWER(v.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(v.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(r.description) LIKE LOWER(CONCAT('%', :keyword, '%')))
    """)
    List<VacancyEntity> searchByStatusAndKeyword(
            @Param("status") VacancyStatus status,
            @Param("keyword") String keyword);
}
