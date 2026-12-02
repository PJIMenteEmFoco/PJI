package br.edu.ifsp.mef.model;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;

@Entity
public class PerguntaRascunhoLeitura {

	@Id
	@GeneratedValue
	private Long id;

	@ManyToOne(optional = false, fetch = FetchType.LAZY)
	@JoinColumn(name = "id_leitura")
	private LeituraGuiada leitura;

	private int ordem;
	private String enunciado;
	private Integer correta;

	@ElementCollection
	@CollectionTable(name = "pergunta_rascunho_leitura_opcao", joinColumns = @JoinColumn(name = "id_pergunta"))
	@OrderColumn(name = "ordem")
	@Column(name = "texto", nullable = false)
	private List<String> opcoes = new ArrayList<>();

	protected PerguntaRascunhoLeitura() {
	}

	PerguntaRascunhoLeitura(LeituraGuiada leitura, int ordem, String enunciado, List<String> opcoes, Integer correta) {
		this.leitura = leitura;
		this.ordem = ordem;
		this.enunciado = enunciado;
		this.opcoes.addAll(opcoes);
		this.correta = correta;
	}

	public String getEnunciado() {
		return enunciado;
	}

	public List<String> getOpcoes() {
		return opcoes;
	}

	public Integer getCorreta() {
		return correta;
	}
}
