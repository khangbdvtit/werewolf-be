package com.werewolf.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werewolf.common.error.ApiException;
import org.junit.jupiter.api.Test;

class GoogleIdTokenVerifierTest {

	@Test
	void parsesMockToken() {
		var id = GoogleIdTokenVerifier.parseMock("mock:alice:Alice Nguyen:alice@x.com");
		assertThat(id.sub()).isEqualTo("mock-alice");
		assertThat(id.name()).isEqualTo("Alice Nguyen");
		assertThat(id.email()).isEqualTo("alice@x.com");
	}

	@Test
	void rejectsMalformedMockTokens() {
		for (var bad : new String[] {null, "", "mock:alice", "mock::Alice", "real:alice:Alice", "mock:a:b:c:d"}) {
			assertThatThrownBy(() -> GoogleIdTokenVerifier.parseMock(bad))
					.isInstanceOf(ApiException.class)
					.extracting(e -> ((ApiException) e).code()).isEqualTo("INVALID_GOOGLE_TOKEN");
		}
	}
}
