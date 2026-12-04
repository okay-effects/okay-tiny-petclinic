/*
 * Copyright 2012-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.springframework.samples.petclinic.owner;

import okay.tiny.Fx.Handler;
import okay.tiny.Has;
import org.springframework.samples.petclinic.owner.Clinic.Owners;
import org.springframework.samples.petclinic.owner.Clinic.PetTypes;
import org.springframework.samples.petclinic.owner.Clinic.Today;

/**
 * One function an effect of the clinic, apart from it: puts any handler of it among those
 * of a {@link Has}, so that javac alone checks that a page's program asks nothing
 * unanswered.
 *
 * @author okay-tiny
 */
@SuppressWarnings("unchecked")
final class Puts {

	private Puts() {
	}

	static <R, P, M extends P, X, A, B> Has<R, M, ? extends Owners, X, B> owners(Has<R, P, M, A, B> in,
			Handler<Owners, X, A, ? super M> handler) {
		return (Has<R, M, ? extends Owners, X, B>) Has.put(in, handler);
	}

	static <R, P, M extends P, X, A, B> Has<R, M, ? extends PetTypes, X, B> types(Has<R, P, M, A, B> in,
			Handler<PetTypes, X, A, ? super M> handler) {
		return (Has<R, M, ? extends PetTypes, X, B>) Has.put(in, handler);
	}

	static <R, P, M extends P, X, A, B> Has<R, M, ? extends Today, X, B> today(Has<R, P, M, A, B> in,
			Handler<Today, X, A, ? super M> handler) {
		return (Has<R, M, ? extends Today, X, B>) Has.put(in, handler);
	}

}
