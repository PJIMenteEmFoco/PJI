package br.edu.ifsp.mef.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.edu.ifsp.mef.model.RelatorioProfessor;

public interface RelatorioProfessorRepository extends JpaRepository<RelatorioProfessor, Long> {

	List<RelatorioProfessor> findByProfessor_IdAndAluno_IdInOrderByDataCriacaoDescIdDesc(
			Long professorId, Collection<Long> alunoIds);

	Optional<RelatorioProfessor> findByIdAndProfessor_Id(Long id, Long professorId);
}
