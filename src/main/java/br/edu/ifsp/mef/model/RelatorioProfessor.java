package br.edu.ifsp.mef.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

@Entity
public class RelatorioProfessor {

	@Id
	@GeneratedValue
	private Long id;

	@ManyToOne(optional = false, fetch = FetchType.LAZY)
	@JoinColumn(name = "id_professor")
	private Professor professor;

	@ManyToOne(optional = false, fetch = FetchType.LAZY)
	@JoinColumn(name = "id_aluno")
	private Aluno aluno;

	@Column(nullable = false, length = 160)
	private String titulo;

	@Column(nullable = false, length = 20000)
	private String observacoes;

	@Column(length = 20000)
	private String estrategias;

	@Column(length = 20000)
	private String proximosPassos;

	@Column(nullable = false, updatable = false)
	private LocalDateTime dataCriacao;

	private LocalDateTime dataAtualizacao;

	protected RelatorioProfessor() {
	}

	public RelatorioProfessor(Professor professor, Aluno aluno) {
		this.professor = professor;
		this.aluno = aluno;
	}

	@PrePersist
	protected void aoCriar() {
		dataCriacao = LocalDateTime.now();
	}

	@PreUpdate
	protected void aoAtualizar() {
		dataAtualizacao = LocalDateTime.now();
	}

	public void atualizarConteudo(String titulo, String observacoes, String estrategias, String proximosPassos) {
		this.titulo = titulo;
		this.observacoes = observacoes;
		this.estrategias = estrategias;
		this.proximosPassos = proximosPassos;
	}

	public Long getId() {
		return id;
	}

	public Aluno getAluno() {
		return aluno;
	}

	public String getTitulo() {
		return titulo;
	}

	public String getObservacoes() {
		return observacoes;
	}

	public String getEstrategias() {
		return estrategias;
	}

	public String getProximosPassos() {
		return proximosPassos;
	}

	public LocalDateTime getDataCriacao() {
		return dataCriacao;
	}

	public LocalDateTime getDataAtualizacao() {
		return dataAtualizacao;
	}
}
