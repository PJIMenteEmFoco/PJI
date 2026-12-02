package br.edu.ifsp.mef.model;
import jakarta.persistence.*;
@Entity
public class MidiaAtividade {
    @Id private Long id;
    private String tipo;
    @Column(columnDefinition="bytea", nullable=false) private byte[] dados;
    protected MidiaAtividade() {}
    public MidiaAtividade(Long id,String tipo,byte[] dados){this.id=id;this.tipo=tipo;this.dados=dados;}
    public String getTipo(){return tipo;}
    public byte[] getDados(){return dados;}
}
