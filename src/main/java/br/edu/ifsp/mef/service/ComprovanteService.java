package br.edu.ifsp.mef.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ComprovanteService {
	private static final Logger log = LoggerFactory.getLogger(ComprovanteService.class);
	private static final int TAMANHO_MAXIMO = 2 * 1024 * 1024;
	private final Path pasta;

	public ComprovanteService(@Value("${mef.cadastro.comprovantes-dir:uploads/comprovantes}") String pasta) {
		this.pasta = Path.of(pasta).toAbsolutePath().normalize();
	}

	@Transactional(propagation = Propagation.MANDATORY)
	public String guardar(MultipartFile arquivo) {
		if (arquivo == null || arquivo.isEmpty())
			throw new IllegalArgumentException("Envie o comprovante de formação do psicopedagogo em PDF.");
		if (arquivo.getSize() > TAMANHO_MAXIMO)
			throw new IllegalArgumentException("O comprovante deve ter até 2 MB.");
		try {
			byte[] conteudo = arquivo.getBytes();
			if (conteudo.length < 5 || !Arrays.equals(Arrays.copyOf(conteudo, 5), new byte[] {'%', 'P', 'D', 'F', '-'}))
				throw new IllegalArgumentException("Envie um arquivo PDF válido como comprovante de formação.");
			Files.createDirectories(pasta);
			Path destino = Files.createTempFile(pasta, "comprovante-", ".pdf");
			// O arquivo só é mantido quando toda a criação da conta é confirmada no banco.
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					if (status != STATUS_COMMITTED) {
						try {
							Files.deleteIfExists(destino);
						} catch (IOException e) {
							log.error("Não foi possível remover o comprovante de um cadastro revertido: {}", destino, e);
						}
					}
				}
			});
			Files.write(destino, conteudo);
			return destino.toString();
		} catch (IOException e) {
			throw new IllegalStateException("Não foi possível guardar o comprovante de formação.", e);
		}
	}
}
