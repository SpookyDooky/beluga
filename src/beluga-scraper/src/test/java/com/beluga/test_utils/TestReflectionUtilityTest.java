package com.beluga.test_utils;

import org.junit.jupiter.api.Test;
import org.opentest4j.AssertionFailedError;

import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnClass;
import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnField;
import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnMethod;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TestReflectionUtilityTest {

	@Test
	void shouldReturnAnnotationPresentOnField() {
		final Deprecated deprecated = assertAnnotationPresentOnField("annotatedField", Annotated.class, Deprecated.class);

		assertNotNull(deprecated);
	}

	@Test
	void shouldThrowAssertionFailedErrorWhenAnnotationIsNotPresentOnField() {
		assertThrows(AssertionFailedError.class, () -> assertAnnotationPresentOnField("field", NotAnnotated.class, Deprecated.class));
	}

	@Test
	void shouldReturnAnnotationPresentOnClass() {
		final Deprecated deprecated = assertAnnotationPresentOnClass(Annotated.class, Deprecated.class);

		assertNotNull(deprecated);
	}

	@Test
	void shouldThrowAssertionFailedErrorWhenAnnotationIsNotPresentOnClass() {
		assertThrows(AssertionFailedError.class, () -> assertAnnotationPresentOnClass(NotAnnotated.class, Deprecated.class));
	}

	@Test
	void shouldReturnAnnotationPresentOnMethod() {
		final Deprecated deprecated = assertAnnotationPresentOnMethod(Annotated.class, Deprecated.class, "annotatedMethod", String.class);

		assertNotNull(deprecated);
	}

	@Test
	void shouldThrowAssertionFailedErrorWhenAnnotationIsNotPresentOnMethod() {
		assertThrows(AssertionFailedError.class, () -> assertAnnotationPresentOnMethod(NotAnnotated.class, Deprecated.class, "method", String.class));
	}

	@Deprecated
	static class Annotated {

		@Deprecated
		private String annotatedField;

		@Deprecated
		public void annotatedMethod(final String value) {
		}
	}

	static class NotAnnotated {

		private String field;

		public void method(final String value) {
		}
	}
}
