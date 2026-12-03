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

import static okay.tiny.Fx.answer;
import static okay.tiny.Fx.handling;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import okay.tiny.Has;
import okay.tiny.Fx.Handler;

import org.junit.jupiter.api.Test;
import org.springframework.samples.petclinic.owner.Clinic.Desk;
import org.springframework.samples.petclinic.owner.Clinic.Found;
import org.springframework.samples.petclinic.owner.Clinic.Outcome;
import org.springframework.samples.petclinic.owner.Clinic.Owners;
import org.springframework.samples.petclinic.owner.Clinic.Problem;
import org.springframework.samples.petclinic.owner.Clinic.Results;
import org.springframework.samples.petclinic.owner.Clinic.Today;

/**
 * The clinic's rules as programs, run under handlers in memory: no Spring, no database,
 * no mocks — and a day that stands still, so a rule about today is tested on the day
 * itself.
 *
 * @author okay-tiny
 */
class ClinicTests {

	static final LocalDate TODAY = LocalDate.of(2026, 3, 15);

	/**
	 * The owners in a list; a pet's name is refused by the database where `taken` says
	 * so.
	 */
	static final class InMemory {

		final List<Owner> owners = new ArrayList<>();

		final List<Owner> saved = new ArrayList<>();

		boolean taken;

		<B, R> Handler<Owners, B, B, R> owners() {
			return handling(Owners.class, op -> switch (op) {
				case Owners.Find find -> answer(find, Optional.<Owner>empty());
				case Owners.Search search -> {
					List<Owner> named = this.owners.stream()
						.filter(owner -> owner.getLastName().startsWith(search.lastName()))
						.toList();
					int pages = (named.size() + search.size() - 1) / search.size();
					int from = Math.min((search.page() - 1) * search.size(), named.size());
					yield answer(search, new Results(named.subList(from, Math.min(from + search.size(), named.size())),
							pages, named.size()));
				}
				case Owners.Save save -> {
					this.saved.add(save.owner());
					yield answer(save, null);
				}
				case Owners.SaveAndFlush save -> {
					if (!this.taken) {
						this.saved.add(save.owner());
					}
					yield answer(save, !this.taken);
				}
			});
		}

		<B, R> Handler<Today, B, B, R> today() {
			return handling(Today.class, op -> switch (op) {
				case Today.Date date -> answer(date, TODAY);
			});
		}

	}

	final InMemory clinic = new InMemory();

	final Desk<?> desk = Has.top()
		.then(p -> Puts.today(p, this.clinic.today()))
		.then(p -> Puts.owners(p, this.clinic.owners()))
		.then(p -> Has.as(p, Desk::new));

	static Owner owner(String lastName) {
		Owner owner = new Owner();
		owner.setLastName(lastName);
		return owner;
	}

	static Pet pet(String name, LocalDate born) {
		Pet pet = new Pet();
		pet.setName(name);
		pet.setBirthDate(born);
		return pet;
	}

	@Test
	void aPetBornTodayIsAddedAndOneBornTomorrowIsNot() {
		Owner owner = owner("Franklin");
		assertThat(this.desk.run(Clinic.addPet(owner, pet("Leo", TODAY), false))).isEqualTo(new Outcome.Done());
		assertThat(this.clinic.saved).containsExactly(owner);

		assertThat(this.desk.run(Clinic.addPet(owner, pet("Max", TODAY.plusDays(1)), false)))
			.isEqualTo(new Outcome.Rejected(List.of(new Problem("birthDate", "typeMismatch.birthDate", null))));
		assertThat(this.clinic.saved).hasSize(1);
	}

	@Test
	void aNameTheOwnerHasIsRefusedAndSoIsOneTheDatabaseRefuses() {
		Owner owner = owner("Franklin");
		Pet leo = pet("Leo", TODAY);
		leo.setId(1); // saved: a pet not yet saved is not one the owner has
		owner.addPet(leo);
		Problem duplicate = new Problem("name", "duplicate", "already exists");
		// the owner has a Leo: refused before anything is saved
		assertThat(this.desk.run(Clinic.addPet(owner, pet("leo", TODAY), false)))
			.isEqualTo(new Outcome.Rejected(List.of(duplicate)));
		// another request took the name at the same moment: the database refuses it, and
		// it is the same refusal
		this.clinic.taken = true;
		assertThat(this.desk.run(Clinic.addPet(owner, pet("Max", TODAY), false)))
			.isEqualTo(new Outcome.Rejected(List.of(duplicate)));
	}

	@Test
	void aVisitIsBookedForTomorrowAndNotForToday() {
		Owner owner = owner("Franklin");
		Pet leo = pet("Leo", TODAY);
		leo.setId(7);
		owner.addPet(leo);
		assertThat(this.desk.run(Clinic.firstVisitDate())).isEqualTo(TODAY.plusDays(1));

		Visit today = new Visit();
		today.setDate(TODAY);
		assertThat(this.desk.run(Clinic.bookVisit(owner, 7, today, false)))
			.isEqualTo(new Outcome.Rejected(List.of(new Problem("date", "typeMismatch.visitDate", null))));

		Visit tomorrow = new Visit();
		tomorrow.setDate(TODAY.plusDays(1));
		assertThat(this.desk.run(Clinic.bookVisit(owner, 7, tomorrow, false))).isEqualTo(new Outcome.Done());
		assertThat(leo.getVisits()).containsExactly(tomorrow);
	}

	@Test
	void aSearchFindsNoneOneManyOrAPageThatIsNotThere() {
		for (String name : List.of("Davis", "Davis", "Black", "Day", "Dante", "Dawson", "Durant")) {
			this.clinic.owners.add(owner(name));
		}
		assertThat(this.desk.run(Clinic.find("Nobody", 1))).isEqualTo(new Found.None());
		assertThat(this.desk.run(Clinic.find(" Black ", 1))).isInstanceOf(Found.One.class);
		// seven owners, five a page: the second page has two, and there is no third
		Found second = this.desk.run(Clinic.find(null, 2));
		assertThat(second).isInstanceOf(Found.Many.class);
		assertThat(((Found.Many) second).results().owners()).hasSize(2);
		assertThat(this.desk.run(Clinic.find("D", 3))).isEqualTo(new Found.OutOfRange("D"));
	}

	@Test
	void anOwnerOfAnotherAddressIsAMismatch() {
		Owner owner = owner("Franklin");
		owner.setId(1);
		assertThat(this.desk.run(Clinic.updateOwner(owner, 2))).isEqualTo(new Outcome.Mismatch());
		assertThat(this.clinic.saved).isEmpty();
		assertThat(this.desk.run(Clinic.updateOwner(owner, 1))).isEqualTo(new Outcome.Done());
	}

}
