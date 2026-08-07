package br.com.pactosolucoes.recrutamento_api.application;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApplicationRepository extends JpaRepository<ApplicationEntity, Long> {

    boolean existsByCandidateIdAndVacancyId(Long candidateId, Long vacancyId);

    List<ApplicationEntity> findByCandidateIdOrderByAppliedAtDesc(Long candidateId);

    long countByVacancyId(Long vacancyId);

    List<ApplicationEntity> findByVacancyIdAndStatusIn(Long vacancyId, List<ApplicationStatus> statuses);

    List<ApplicationEntity> findByVacancyIdOrderByAppliedAtDesc(Long vacancyId);
}
