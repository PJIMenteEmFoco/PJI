package br.edu.ifsp.mef.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import br.edu.ifsp.mef.model.ConviteTurma;
import jakarta.persistence.LockModeType;

public interface ConviteTurmaRepository extends JpaRepository<ConviteTurma, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ConviteTurma> findByToken(String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ConviteTurma> findByIdAndTokenIsNull(Long id);
}
