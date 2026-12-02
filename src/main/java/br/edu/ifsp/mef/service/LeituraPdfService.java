package br.edu.ifsp.mef.service;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LeituraPdfService {
    private static final int MAX_PAGINAS = 20;
    private static final int MAX_TEXTO = 40_000;

    public record Extracao(String texto, List<Integer> paginasSemTexto) {}

    private final Path tessdata;
    private final String idioma;

    public LeituraPdfService(@Value("${mef.leitura.ocr.tessdata:tessdata}") String tessdata,
            @Value("${mef.leitura.ocr.idioma:por}") String idioma) {
        this.tessdata = Path.of(tessdata).toAbsolutePath().normalize();
        this.idioma = idioma.strip();
    }

    public Extracao extrair(Path arquivo) {
        try (var pdf = Loader.loadPDF(arquivo.toFile())) {
            if (pdf.getNumberOfPages() > MAX_PAGINAS) {
                throw new IllegalArgumentException("Use um PDF de até 20 páginas para a extração.");
            }
            var extrator = new PDFTextStripper();
            extrator.setSortByPosition(true);
            var renderizador = new PDFRenderer(pdf);
            renderizador.setSubsamplingAllowed(true);
            var texto = new StringBuilder();
            List<Integer> paginasSemTexto = new ArrayList<>();
            Tesseract ocr = null;
            for (int pagina = 1; pagina <= pdf.getNumberOfPages(); pagina++) {
                extrator.setStartPage(pagina);
                extrator.setEndPage(pagina);
                String conteudo = extrator.getText(pdf).strip();
                if (conteudo.codePoints().noneMatch(Character::isLetterOrDigit)) {
                    if (ocr == null) {
                        ocr = configurarOcr();
                    }
                    PDRectangle tamanho = pdf.getPage(pagina - 1).getCropBox();
                    float maiorLado = Math.max(tamanho.getWidth(), tamanho.getHeight());
                    float escala = Math.min(3, 3000 / Math.max(1, maiorLado));
                    BufferedImage imagem = renderizador.renderImage(pagina - 1, escala, ImageType.GRAY);
                    try {
                        conteudo = reconhecer(ocr, imagem, pagina).strip();
                    } finally {
                        imagem.flush();
                    }
                }
                if (conteudo.isBlank()) {
                    paginasSemTexto.add(pagina);
                    continue;
                }
                if (!texto.isEmpty()) {
                    texto.append("\n\n");
                }
                texto.append(conteudo);
                if (texto.length() > MAX_TEXTO) {
                    throw new IllegalArgumentException("O PDF excede 40 mil caracteres. Divida o material antes de extrair.");
                }
            }
            if (texto.isEmpty()) {
                throw new IllegalArgumentException("Nenhum texto foi identificado no PDF.");
            }
            return new Extracao(texto.toString(), paginasSemTexto);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Não foi possível ler o PDF. Confira se o arquivo abre e se está sem senha.", ex);
        }
    }

    private Tesseract configurarOcr() {
        if (!idioma.matches("[a-zA-Z0-9_]+(\\+[a-zA-Z0-9_]+)*")) {
            throw new IllegalArgumentException("Confira o código do idioma configurado para o OCR.");
        }
        for (String codigo : idioma.split("\\+")) {
            Path modelo = tessdata.resolve(codigo + ".traineddata");
            if (!Files.isRegularFile(modelo) || !Files.isReadable(modelo)) {
                throw new IllegalArgumentException("O OCR precisa de " + codigo
                        + ".traineddata. Coloque o arquivo na pasta tessdata ou configure MEF_LEITURA_OCR_TESSDATA.");
            }
        }
        var ocr = new Tesseract();
        ocr.setDatapath(tessdata.toString());
        ocr.setLanguage(idioma);
        return ocr;
    }

    private String reconhecer(Tesseract ocr, BufferedImage imagem, int pagina) {
        try {
            return ocr.doOCR(imagem);
        } catch (TesseractException | IllegalStateException ex) {
            throw new IllegalArgumentException("O OCR falhou na página " + pagina
                    + ". Confira os arquivos de idioma ou insira o texto manualmente.", ex);
        } catch (LinkageError ex) {
            throw new IllegalArgumentException("Não foi possível carregar as bibliotecas nativas do Tess4J"
                    + " para o OCR da página " + pagina + ".", ex);
        }
    }
}
