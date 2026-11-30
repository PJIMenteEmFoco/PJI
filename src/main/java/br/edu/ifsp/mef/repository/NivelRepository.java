package br.edu.ifsp.mef.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import br.edu.ifsp.mef.model.Nivel;

public interface NivelRepository extends JpaRepository<Nivel, Long> {
	Optional<Nivel> findFirstByOrderByIdAsc();

	List<Nivel> findAllByOrderByIdAsc();
}
