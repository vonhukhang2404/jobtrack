package com.khang.jobtrack.controller;

import com.khang.jobtrack.common.TextSearch;
import com.khang.jobtrack.entity.Company;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import com.khang.jobtrack.dto.CompanyForm;
import com.khang.jobtrack.entity.Company;
import com.khang.jobtrack.service.CompanyService;
import com.khang.jobtrack.service.UserService;
import jakarta.validation.Valid;
import org.springframework.beans.propertyeditors.StringTrimmerEditor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import com.khang.jobtrack.entity.User;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/companies")
public class CompanyController {
    private final UserService userService;
    private final CompanyService companyService;

    public CompanyController(UserService userService, CompanyService companyService) {
        this.userService = userService;
        this.companyService = companyService;
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(String.class, new StringTrimmerEditor(true));
    }

    @GetMapping
    public String list(@AuthenticationPrincipal UserDetails userDetails,
                       @RequestParam(required = false) String q,
                       @RequestParam(defaultValue = "new") String sort,
                       Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        List<Company> all = companyService.findAllByUser(user);
        Stream<Company> found = all.stream().filter(c -> TextSearch.matches(q, c.getName(), c.getIndustry(), c.getMemo()));
        if ("name".equals(sort)) {
            found = found.sorted(Comparator.comparing(Company::getName));
        }
        model.addAttribute("companies", found.toList());
        model.addAttribute("totalCount", all.size());
        model.addAttribute("q", q);
        model.addAttribute("sort", sort);
        return "companies/list";
    }

    @GetMapping("/new")
    public String newForm(Model model) {
        model.addAttribute("companyForm", new CompanyForm());
        return "companies/form";
    }

    @PostMapping
    public String create(@AuthenticationPrincipal UserDetails userDetails,
                         @Valid @ModelAttribute CompanyForm companyForm,
                         BindingResult bindingResult,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (companyService.isNameTaken(user, companyForm.getName())) {
            bindingResult.rejectValue("name", "valid.company.duplicate");
        }

        if (bindingResult.hasErrors()) {
            return "companies/form";
        }
        companyService.create(user, companyForm);

        redirectAttributes.addFlashAttribute("messageKey", "flash.created");
        return "redirect:/companies";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@AuthenticationPrincipal UserDetails userDetails,
                           @PathVariable Long id,
                           Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        Company company = companyService.findOwned(user, id);

        CompanyForm form = new CompanyForm();
        form.setName(company.getName());
        form.setIndustry(company.getIndustry());
        form.setUrl(company.getUrl());
        form.setMemo(company.getMemo());

        model.addAttribute("companyForm", form);
        model.addAttribute("companyId", id);
        return "companies/form";
    }

    @PostMapping("/{id}")
    public String update(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id,
                         @Valid @ModelAttribute CompanyForm companyForm,
                         BindingResult bindingResult,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        User user = userService.findByEmail(userDetails.getUsername());

        if (companyService.isNameTakenByOther(user, companyForm.getName(), id)) {
            bindingResult.rejectValue("name", "valid.company.duplicate");
        }

        if (bindingResult.hasErrors()) {
            model.addAttribute("companyId", id);
            return "companies/form";
        }
        companyService.update(user, id, companyForm);

        redirectAttributes.addFlashAttribute("messageKey", "flash.updated");
        return "redirect:/companies";
    }

    @PostMapping("/{id}/delete")
    public String delete(@AuthenticationPrincipal UserDetails userDetails,
                         @PathVariable Long id,
                         RedirectAttributes redirectAttributes) {

        User user = userService.findByEmail(userDetails.getUsername());

        companyService.delete(user, id);

        redirectAttributes.addFlashAttribute("messageKey", "flash.deleted");
        return "redirect:/companies";
    }
}