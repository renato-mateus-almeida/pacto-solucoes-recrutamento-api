package br.com.pactosolucoes.recrutamento_api.evaluation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface EvaluationRepository extends JpaRepository<EvaluationEntity, Long> {

    Optional<EvaluationEntity> findByApplicationId(Long applicationId);

    boolean existsByApplicationId(Long applicationId);
}
