package br.edu.ifsp.mef.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import br.edu.ifsp.mef.model.Aluno;

public interface AlunoRepository extends JpaRepository<Aluno, Long> {
	Optional <Aluno> findByEmailIgnoreCase(String email);

	@Modifying
	@Query("""
			UPDATE Aluno a SET a.tempoFoco = :minutos
			WHERE a.id = :alunoId AND a.perfil = 'ALUNO'
			AND EXISTS (
				SELECT 1 FROM Turma t JOIN t.usuarios membro JOIN t.usuarios aluno
				WHERE membro.id = :psicopedagogoId AND aluno.id = a.id
			)
			""")
	int atualizarTempoFocoDoAlunoVinculado(@Param("alunoId") Long alunoId,
			@Param("psicopedagogoId") Long psicopedagogoId, @Param("minutos") float minutos);
}
