package com.smartfinance;

import com.smartfinance.controllers.CategoryResource;
import com.smartfinance.dto.CategoryRequestDTO;
import com.smartfinance.dto.CategoryResponseDTO;
import com.smartfinance.services.exceptions.DataBaseException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:categorytest;DB_CLOSE_DELAY=-1")
class CategoryAuthorizationTest {
    @Autowired
    private CategoryResource categories;

    @Test
    @WithMockUser(roles = "USER")
    void userCanReadButCannotModifyCategories() {
        assertFalse(categories.findAll().getBody().isEmpty());
        assertThrows(AccessDeniedException.class, () -> categories.insert(new CategoryRequestDTO("Test")));
        assertThrows(AccessDeniedException.class, () -> categories.update(1L, new CategoryRequestDTO("Test")));
        assertThrows(AccessDeniedException.class, () -> categories.delete(1L));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCanManageCategoriesButCannotDeleteOneInUse() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/categories");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            CategoryResponseDTO created = categories.insert(new CategoryRequestDTO("Temporary")).getBody();
            assertNotNull(created);
            assertEquals("Updated", categories.update(created.id(), new CategoryRequestDTO("Updated")).getBody().name());
            assertEquals(204, categories.delete(created.id()).getStatusCode().value());
            assertThrows(DataBaseException.class, () -> categories.delete(1L));
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }
}
