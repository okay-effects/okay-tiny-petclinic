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

import java.util.Optional;

import okay.tiny.Has;

import org.springframework.samples.petclinic.owner.Clinic.Desk;
import org.springframework.samples.petclinic.owner.Clinic.Found;
import org.springframework.samples.petclinic.owner.Clinic.Outcome;
import org.springframework.samples.petclinic.owner.Clinic.Owners;
import org.springframework.samples.petclinic.owner.Clinic.Results;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;

import jakarta.validation.Valid;

import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * @author Juergen Hoeller
 * @author Ken Krebs
 * @author Arjen Poutsma
 * @author Michael Isvy
 * @author Wick Dynex
 */
@Controller
class OwnerController {

	private static final String VIEWS_OWNER_CREATE_OR_UPDATE_FORM = "owners/createOrUpdateOwnerForm";

	/**
	 * The clinic's programs are run here, under handlers made of the repository: put
	 * once.
	 */
	private final Desk<?> desk;

	public OwnerController(OwnerRepository owners) {
		ClinicHandlers handlers = new ClinicHandlers(owners, null);
		this.desk = Has.top()
			.then(p -> Puts.today(p, handlers.today()))
			.then(p -> Puts.owners(p, handlers.owners()))
			.then(p -> Has.as(p, Desk::new));
	}

	@InitBinder
	public void setAllowedFields(WebDataBinder dataBinder) {
		dataBinder.setDisallowedFields("id", "*.id");
	}

	@ModelAttribute("owner")
	public Owner findOwner(@PathVariable(name = "ownerId", required = false) Integer ownerId) {
		return ownerId == null ? new Owner()
				: found(ownerId).orElseThrow(() -> new IllegalArgumentException("Owner not found with id: " + ownerId
						+ ". Please ensure the ID is correct " + "and the owner exists in the database."));
	}

	@GetMapping("/owners/new")
	public String initCreationForm() {
		return VIEWS_OWNER_CREATE_OR_UPDATE_FORM;
	}

	@PostMapping("/owners/new")
	public String processCreationForm(@Valid Owner owner, BindingResult result, RedirectAttributes redirectAttributes) {
		if (result.hasErrors()) {
			redirectAttributes.addFlashAttribute("error", "There was an error in creating the owner.");
			return VIEWS_OWNER_CREATE_OR_UPDATE_FORM;
		}

		this.desk.run(Clinic.createOwner(owner));
		redirectAttributes.addFlashAttribute("message", "New Owner Created");
		return "redirect:/owners/" + owner.getId();
	}

	@GetMapping("/owners/find")
	public String initFindForm() {
		return "owners/findOwners";
	}

	@GetMapping("/owners")
	public String processFindForm(@RequestParam(defaultValue = "1") int page, Owner owner, BindingResult result,
			Model model, RedirectAttributes redirectAttributes) {
		// allow parameterless GET request for /owners to return all records
		return switch (this.desk.run(Clinic.find(owner.getLastName(), page))) {
			case Found.OutOfRange outOfRange -> {
				redirectAttributes.addAttribute("page", 1);
				if (!outOfRange.lastName().isEmpty()) {
					redirectAttributes.addAttribute("lastName", outOfRange.lastName());
				}
				yield "redirect:/owners";
			}
			case Found.None none -> {
				result.rejectValue("lastName", "notFound", "not found");
				yield "owners/findOwners";
			}
			case Found.One one -> "redirect:/owners/" + one.owner().getId();
			case Found.Many many -> addPaginationModel(many.page(), model, many.results());
		};
	}

	private String addPaginationModel(int page, Model model, Results paginated) {
		model.addAttribute("currentPage", page);
		model.addAttribute("totalPages", paginated.totalPages());
		model.addAttribute("totalItems", paginated.total());
		model.addAttribute("listOwners", paginated.owners());
		return "owners/ownersList";
	}

	@GetMapping("/owners/{ownerId}/edit")
	public String initUpdateOwnerForm() {
		return VIEWS_OWNER_CREATE_OR_UPDATE_FORM;
	}

	@PostMapping("/owners/{ownerId}/edit")
	public String processUpdateOwnerForm(@Valid Owner owner, BindingResult result, @PathVariable("ownerId") int ownerId,
			RedirectAttributes redirectAttributes) {
		if (result.hasErrors()) {
			redirectAttributes.addFlashAttribute("error", "There was an error in updating the owner.");
			return VIEWS_OWNER_CREATE_OR_UPDATE_FORM;
		}

		if (this.desk.run(Clinic.updateOwner(owner, ownerId)) instanceof Outcome.Mismatch) {
			result.rejectValue("id", "mismatch", "The owner ID in the form does not match the URL.");
			redirectAttributes.addFlashAttribute("error", "Owner ID mismatch. Please try again.");
			return "redirect:/owners/{ownerId}/edit";
		}

		redirectAttributes.addFlashAttribute("message", "Owner Values Updated");
		return "redirect:/owners/{ownerId}";
	}

	/**
	 * Custom handler for displaying an owner.
	 * @param ownerId the ID of the owner to display
	 * @return a ModelMap with the model attributes for the view
	 */
	@GetMapping("/owners/{ownerId}")
	public ModelAndView showOwner(@PathVariable("ownerId") int ownerId) {
		ModelAndView mav = new ModelAndView("owners/ownerDetails");
		Owner owner = found(ownerId).orElseThrow(() -> new IllegalArgumentException(
				"Owner not found with id: " + ownerId + ". Please ensure the ID is correct "));
		mav.addObject(owner);
		return mav;
	}

	private Optional<Owner> found(int ownerId) {
		return this.desk.run(perform(new Owners.Find(ownerId)));
	}

}
