package com.accountsnapshot;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import javax.inject.Inject;
import net.runelite.client.RuneLite;

public final class SectionStore
{
	private static final String ROOT_DIRECTORY = "account-snapshot";
	private final Gson gson;

	@Inject
	SectionStore(Gson gson)
	{
		this.gson = gson;
	}

	Path accountDirectory(String accountName) throws IOException
	{
		Path root = RuneLite.RUNELITE_DIR.toPath().resolve(ROOT_DIRECTORY);
		Path directory = root.resolve(sanitize(accountName));
		Files.createDirectories(directory);
		return directory;
	}

	void writeSection(String accountName, String section, SectionEnvelope envelope) throws IOException
	{
		writeJson(accountDirectory(accountName).resolve(section + ".json"), gson.toJson(envelope));
	}

	Optional<JsonElement> readSection(String accountName, String section) throws IOException
	{
		Path file = accountDirectory(accountName).resolve(section + ".json");
		if (!Files.exists(file))
		{
			return Optional.empty();
		}
		return Optional.of(gson.fromJson(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), JsonElement.class));
	}

	Path writeLatest(String accountName, String json) throws IOException
	{
		Path file = accountDirectory(accountName).resolve("latest-snapshot.json");
		writeJson(file, json);
		return file;
	}

	private static void writeJson(Path target, String json) throws IOException
	{
		Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
		Files.write(temporary, json.getBytes(StandardCharsets.UTF_8));
		try
		{
			Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		}
		catch (AtomicMoveNotSupportedException ex)
		{
			Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	static String sanitize(String accountName)
	{
		String sanitized = accountName == null ? "unknown" : accountName.trim().replaceAll("[^A-Za-z0-9 _-]", "_");
		return sanitized.isEmpty() ? "unknown" : sanitized;
	}
}
