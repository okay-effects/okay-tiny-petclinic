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

import java.time.LocalDate;
import java.util.List;

import okay.tiny.Fx.Handler;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.samples.petclinic.owner.Clinic.Owners;
import org.springframework.samples.petclinic.owner.Clinic.PetTypes;
import org.springframework.samples.petclinic.owner.Clinic.Problem;
import org.springframework.samples.petclinic.owner.Clinic.Results;
import org.springframework.samples.petclinic.owner.Clinic.Today;
import org.springframework.validation.BindingResult;

/**
 * Where the clinic's effects are answered: the owners by Spring Data's repository, today
 * by the system's clock. The one place the programs of {@link Clinic} reach anything; a
 * test that wants another world gives other handlers, or — as the controllers' tests do —
 * other repositories.
 *
 * @author okay-tiny
 */
final class ClinicHandlers {

	private final OwnerRepository owners;

	private final PetTypeRepository types;

	ClinicHandlers(OwnerRepository owners, PetTypeRepository types) {
		this.owners = owners;
		this.types = types;
	}

	<B, R> Handler<Owners, B, B, R> owners() {
		return handling(Owners.class, op -> switch (op) {
			case Owners.Find find -> answer(find, this.owners.findById(find.id()));
			case Owners.Search search -> answer(search, results(this.owners
				.findByLastNameStartingWith(search.lastName(), PageRequest.of(search.page() - 1, search.size()))));
			case Owners.Save save -> {
				this.owners.save(save.owner());
				yield answer(save, null);
			}
			case Owners.SaveAndFlush save -> answer(save, savedAtOnce(save.owner()));
		});
	}

	<B, R> Handler<PetTypes, B, B, R> types() {
		return handling(PetTypes.class, op -> switch (op) {
			case PetTypes.All all -> answer(all, this.types.findPetTypes());
		});
	}

	<B, R> Handler<Today, B, B, R> today() {
		return handling(Today.class, op -> switch (op) {
			case Today.Date date -> answer(date, LocalDate.now());
		});
	}

	/**
	 * What the clinic's rules refused, put into the form, as the controllers did
	 * themselves before.
	 */
	static void reject(BindingResult result, List<Problem> problems) {
		for (Problem problem : problems) {
			if (problem.message() == null) {
				result.rejectValue(problem.field(), problem.code());
			}
			else {
				result.rejectValue(problem.field(), problem.code(), problem.message());
			}
		}
	}

	private static Results results(Page<Owner> page) {
		return new Results(page.getContent(), page.getTotalPages(), page.getTotalElements());
	}

	/**
	 * False where the database refused a pet's name that is taken; any other refusal is
	 * thrown as it was.
	 */
	private boolean savedAtOnce(Owner owner) {
		try {
			this.owners.saveAndFlush(owner);
			return true;
		}
		catch (DataIntegrityViolationException ex) {
			String message = ex.getMessage();
			if (message == null || !message.toLowerCase().contains("unique_owner_pet_name")) {
				throw ex;
			}
			return false;
		}
	}

}
