package net.yozmnews.clusterquality.common;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 표본 디렉터리의 파일 쓰기 · 해시 — 이미 있는 파일은 덮지 않고, 바꿔 쓰는 파일은 임시 파일을 쓴 뒤 옮긴다.
 */
public final class DataFiles {

	private DataFiles() {
	}

	/**
	 * 새 파일로 쓴다(UTF-8).
	 *
	 * @param path 파일
	 * @param text 내용
	 * @throws LabelError 이미 있다 — 덮지 않는다
	 */
	public static void writeNew(Path path, String text) throws LabelError {
		try {
			Files.writeString(path, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
		}
		catch (FileAlreadyExistsException error) {
			throw new LabelError(path + " 가 이미 있다 — 덮지 않는다");
		}
		catch (IOException error) {
			throw new UncheckedIOException(error);
		}
	}

	/**
	 * 파일을 바꿔 쓴다 — 임시 파일을 쓴 뒤 옮겨, 쓰다 멈춰도 앞의 내용이 반쯤 지워지지 않게 한다.
	 *
	 * @param path 파일
	 * @param text 내용
	 */
	public static void replace(Path path, String text) {
		Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
		try {
			Files.writeString(temporary, text, StandardCharsets.UTF_8);
			Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		}
		catch (IOException error) {
			throw new UncheckedIOException(error);
		}
	}

	/**
	 * 파일의 sha256 — 파일 전체를 메모리에 올리지 않고 읽는다(덤프 파일에도 쓴다).
	 *
	 * @param path 파일
	 * @return 소문자 16진
	 */
	public static String sha256(Path path) {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		}
		catch (NoSuchAlgorithmException error) {
			throw new IllegalStateException(error);
		}
		try (InputStream input = new DigestInputStream(Files.newInputStream(path), digest)) {
			input.transferTo(OutputStream.nullOutputStream());
		}
		catch (IOException error) {
			throw new UncheckedIOException(error);
		}
		return HexFormat.of().formatHex(digest.digest());
	}
}
