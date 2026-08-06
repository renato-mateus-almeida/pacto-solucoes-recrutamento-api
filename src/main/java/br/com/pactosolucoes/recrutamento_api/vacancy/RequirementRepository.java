package br.com.pactosolucoes.recrutamento_api.vacancy;

import org.springframework.data.jpa.repository.JpaRepository;

public interface RequirementRepository extends JpaRepository<RequirementEntity, Long> {
}
