package br.edu.ifsp.mef.service;

import java.util.List;

import org.springframework.stereotype.Service;
import br.edu.ifsp.mef.model.Aluno;
import br.edu.ifsp.mef.model.Nivel;
import br.edu.ifsp.mef.repository.NivelRepository;

@Service
public class NivelService {

	private final NivelRepository nivelRepository;

	public NivelService(NivelRepository nivelRepository) {
		this.nivelRepository = nivelRepository;
	}

	public Nivel getById(long id) {
		return nivelRepository.findById(id).orElse(null);
	}

	public Nivel nivelInicial() {
		return nivelRepository.findFirstByOrderByIdAsc().orElse(null);
	}

	public boolean atualizarNivel(Aluno aluno, double xpAnterior) {
		List<Nivel> niveis = nivelRepository.findAllByOrderByIdAsc();
		if (niveis.isEmpty()) {
			return false;
		}
		int anterior = indiceAlcancado(niveis, aluno.getNivel(), xpAnterior);
		int atual = indiceAlcancado(niveis, niveis.get(anterior), aluno.getXp());
		aluno.setNivel(niveis.get(atual));
		return atual > anterior;
	}

	private static int indiceAlcancado(List<Nivel> niveis, Nivel nivelGravado, double saldo) {
		int indice = 0;
		while (indice < niveis.size() - 1) {
			Nivel atual = niveis.get(indice);
			Double limite = atual.getQuantidadeXp();
			boolean nivelJaSuperado = nivelGravado != null && atual.getId() < nivelGravado.getId();
			if (!nivelJaSuperado && (limite == null || !Double.isFinite(limite) || saldo < limite)) {
				break;
			}
			indice++;
		}
		return indice;
	}
}
