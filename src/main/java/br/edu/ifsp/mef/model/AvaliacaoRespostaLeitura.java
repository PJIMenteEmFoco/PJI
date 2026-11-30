package br.edu.ifsp.mef.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public class AvaliacaoRespostaLeitura {
    private String enunciado;

    @Column(length = 1200)
    private String resposta;

    @Enumerated(EnumType.STRING)
    private RespostaPerguntaLeituraGuiada classificacao;

    @Column(length = 400)
    private String feedback;

    protected AvaliacaoRespostaLeitura() {}

    public AvaliacaoRespostaLeitura(String enunciado, String resposta,
            RespostaPerguntaLeituraGuiada classificacao, String feedback) {
        this.enunciado = enunciado;
        this.resposta = resposta;
        this.classificacao = classificacao;
        this.feedback = feedback;
    }

    public String getEnunciado() { return enunciado; }
    public String getResposta() { return resposta; }
    public RespostaPerguntaLeituraGuiada getClassificacao() { return classificacao; }
    public String getFeedback() { return feedback; }
}
