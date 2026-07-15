package com.accountsnapshot;

import com.google.gson.JsonElement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class SectionEnvelope
{
	private final int schemaVersion = 1;
	private final String observedAt;
	private final Coverage coverage;
	private final JsonElement data;

	public SectionEnvelope(Instant observedAt, boolean complete, List<String> observed, List<String> pending, JsonElement data)
	{
		this.observedAt = observedAt.toString();
		this.coverage = new Coverage(complete, observed, pending);
		this.data = data;
	}

	public String getObservedAt() { return observedAt; }
	public Coverage getCoverage() { return coverage; }
	public JsonElement getData() { return data; }

	public static final class Coverage
	{
		private final boolean complete;
		private final List<String> observed;
		private final List<String> pending;

		private Coverage(boolean complete, List<String> observed, List<String> pending)
		{
			this.complete = complete;
			this.observed = new ArrayList<>(observed);
			this.pending = new ArrayList<>(pending);
		}

		public boolean isComplete() { return complete; }
		public List<String> getObserved() { return observed; }
		public List<String> getPending() { return pending; }
	}
}
