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

import static okay.tiny.Fx.perform;
import static okay.tiny.Fx.pure;
import static okay.tiny.direct.Do.$;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import okay.tiny.Boundary;
import okay.tiny.Fx.Comp;
import okay.tiny.Fx.Op;
import okay.tiny.direct.Direct;

/**
 * What the pages of owners, pets and visits decide, as programs over the effects they
 * ask: the owners (a database), the kinds of pet, and today's date. Nothing of Spring is
 * here; the controllers run these programs under handlers made of the repositories
 * ({@link ClinicHandlers}), and a test may run them under others.
 *
 * <p>
 * A rule that refuses what a form says does not write into the form: it gives a
 * {@link Problem}, a value, and the controller puts it into its {@code BindingResult}.
 *
 * @author okay-tiny
 */
final class Clinic {

	private Clinic() {
	}

	/** The owners, and their pets and visits with them. */
	sealed interface Owners {

		record Find(int id) implements Owners, Op<Optional<Owner>, Owners> {
		}

		/** The page of the owners whose last name starts so: pages are counted from 1. */
		record Search(String lastName, int page, int size) implements Owners, Op<Results, Owners> {
		}

		record Save(Owner owner) implements Owners, Op<Void, Owners> {
		}

		/**
		 * Saved at once. Answered false where the database refused a pet's name that
		 * another took at the same moment: the rule that a name is not used twice, held
		 * by the database where a check could not.
		 */
		record SaveAndFlush(Owner owner) implements Owners, Op<Boolean, Owners> {
		}

	}

	/** The kinds of pet there are. */
	sealed interface PetTypes {

		record All() implements PetTypes, Op<List<PetType>, PetTypes> {
		}

	}

	/** Today's date: what the rules of birth dates and visits are measured against. */
	sealed interface Today {

		record Date() implements Today, Op<LocalDate, Today> {
		}

	}

	/** A page of owners found. */
	record Results(List<Owner> owners, int totalPages, long total) {
	}

	/**
	 * What a rule refused in a form: a field, a code of the messages, and a default
	 * message, or none.
	 */
	record Problem(String field, String code, String message) {
	}

	/** What a form's program ended with. */
	sealed interface Outcome {

		/** Done: saved. */
		record Done() implements Outcome {
		}

		/**
		 * The form again, with these problems — none, where the form's own validation
		 * refused it.
		 */
		record Rejected(List<Problem> problems) implements Outcome {
		}

		/** The owner of the form is not the owner of the address. */
		record Mismatch() implements Outcome {
		}

	}

	/** What a search of owners found. */
	sealed interface Found {

		/** The page asked is not one of the pages there are: ask again for the first. */
		record OutOfRange(String lastName) implements Found {
		}

		record None() implements Found {
		}

		record One(Owner owner) implements Found {
		}

		record Many(int page, Results results) implements Found {
		}

	}

	/**
	 * The entry points of the owners' and the visits' pages: these effects, and their
	 * handlers put once.
	 */
	static final class Desk<V extends Owners & Today> extends Boundary.Named<V> {

		Desk(Boundary.Fixed<? extends V> handlers) {
			super(handlers);
		}

	}

	/** The entry points of the pets' pages: the kinds of pet too. */
	static final class PetDesk<V extends Owners & PetTypes & Today> extends Boundary.Named<V> {

		PetDesk(Boundary.Fixed<? extends V> handlers) {
			super(handlers);
		}

	}

	static final int PAGE_SIZE = 5;

	private static final Outcome DONE = new Outcome.Done();

	private static final Problem DUPLICATE_NAME = new Problem("name", "duplicate", "already exists");

	// ---- owners

	static <R extends Owners> Comp<Outcome, R> createOwner(Owner owner) {
		return perform(new Owners.Save(owner)).map(saved -> DONE);
	}

	static <R extends Owners> Comp<Outcome, R> updateOwner(Owner owner, int ownerId) {
		if (!Objects.equals(owner.getId(), ownerId)) {
			return pure(new Outcome.Mismatch());
		}
		owner.setId(ownerId);
		return perform(new Owners.Save(owner)).map(saved -> DONE);
	}

	/** The owners whose last name starts so — none given: all — on the page asked. */
	static <R extends Owners> Comp<Found, R> find(String lastName, int page) {
		String name = lastName == null ? "" : lastName.strip();
		return perform(new Owners.Search(name, Math.max(page, 1), PAGE_SIZE)).map(results -> {
			if (page < 1 || page > Math.max(results.totalPages(), 1)) {
				return new Found.OutOfRange(name);
			}
			if (results.owners().isEmpty()) {
				return new Found.None();
			}
			if (results.total() == 1) {
				return new Found.One(results.owners().get(0));
			}
			return new Found.Many(page, results);
		});
	}

	// ---- pets

	/**
	 * A new pet of the owner. `invalid`: the form's own validation refused it already.
	 */
	@Direct
	static <R extends Owners & Today> Comp<Outcome, R> addPet(Owner owner, Pet pet, boolean invalid) {
		LocalDate today = $(perform(new Today.Date()));
		List<Problem> problems = new ArrayList<>();
		if (hasText(pet.getName()) && pet.isNew() && owner.getPet(pet.getName(), true) != null) {
			problems.add(DUPLICATE_NAME);
		}
		bornBy(pet, today, problems);
		if (invalid || !problems.isEmpty()) {
			return pure(new Outcome.Rejected(problems));
		}
		owner.addPet(pet);
		return saved(owner);
	}

	/** A pet of the owner changed: its name, its birth date, its kind. */
	@Direct
	static <R extends Owners & Today> Comp<Outcome, R> updatePet(Owner owner, Pet pet, boolean invalid) {
		LocalDate today = $(perform(new Today.Date()));
		List<Problem> problems = new ArrayList<>();
		if (hasText(pet.getName())) {
			Pet named = owner.getPet(pet.getName(), false);
			if (named != null && !Objects.equals(named.getId(), pet.getId())) {
				problems.add(DUPLICATE_NAME);
			}
		}
		bornBy(pet, today, problems);
		if (invalid || !problems.isEmpty()) {
			return pure(new Outcome.Rejected(problems));
		}
		Integer id = pet.getId();
		if (id == null) {
			throw new IllegalStateException("'pet.getId()' must not be null");
		}
		Pet existing = owner.getPet(id);
		if (existing != null) {
			existing.setName(pet.getName());
			existing.setBirthDate(pet.getBirthDate());
			existing.setType(pet.getType());
		}
		else {
			owner.addPet(pet);
		}
		return saved(owner);
	}

	private static void bornBy(Pet pet, LocalDate today, List<Problem> problems) {
		if (pet.getBirthDate() != null && pet.getBirthDate().isAfter(today)) {
			problems.add(new Problem("birthDate", "typeMismatch.birthDate", null));
		}
	}

	/**
	 * Saved at once; a name taken at the same moment by another is refused as any
	 * duplicate is.
	 */
	@Direct
	private static <R extends Owners> Comp<Outcome, R> saved(Owner owner) {
		boolean saved = $(perform(new Owners.SaveAndFlush(owner)));
		return pure(saved ? DONE : new Outcome.Rejected(List.of(DUPLICATE_NAME)));
	}

	private static boolean hasText(String text) {
		return text != null && !text.isBlank();
	}

	// ---- visits

	/** The first day a visit may be booked for: tomorrow. */
	static <R extends Today> Comp<LocalDate, R> firstVisitDate() {
		return perform(new Today.Date()).map(today -> today.plusDays(1));
	}

	/** A visit booked for a pet of the owner: on a day after today. */
	@Direct
	static <R extends Owners & Today> Comp<Outcome, R> bookVisit(Owner owner, int petId, Visit visit, boolean invalid) {
		LocalDate today = $(perform(new Today.Date()));
		if (visit.getDate() != null && !visit.getDate().isAfter(today)) {
			return pure(new Outcome.Rejected(List.of(new Problem("date", "typeMismatch.visitDate", null))));
		}
		if (invalid) {
			return pure(new Outcome.Rejected(List.of()));
		}
		owner.addVisit(petId, visit);
		$(perform(new Owners.Save(owner)));
		return pure(DONE);
	}

}
