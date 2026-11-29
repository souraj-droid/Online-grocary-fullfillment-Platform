package com.freshcart.product.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.freshcart.product.config.RoleCheckInterceptor;
import com.freshcart.product.dto.ProductRequest;
import com.freshcart.product.dto.ProductResponse;
import com.freshcart.product.service.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Contract tests for the Product API. They lock the published JSON schema and
 * the ADMIN-only mutation rule without needing Docker or Eureka.
 */
@WebMvcTest(ProductController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(RoleCheckInterceptor.class)
class ProductApiContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ProductService productService;

    private ProductResponse sampleResponse() {
        return new ProductResponse(
                1L, "Organic Honey", "Pure forest honey", "Food", "NatureFresh",
                new BigDecimal("120"), new BigDecimal("10"), new BigDecimal("110"),
                50, "500g", LocalDate.of(2027, 1, 1), "honey.png", Boolean.TRUE,
                LocalDateTime.of(2026, 1, 1, 10, 0), LocalDateTime.of(2026, 1, 1, 10, 0));
    }

    private ProductRequest sampleRequest() {
        ProductRequest request = new ProductRequest();
        request.setName("Organic Honey");
        request.setDescription("Pure forest honey");
        request.setCategory("Food");
        request.setBrand("NatureFresh");
        request.setPrice(new BigDecimal("120"));
        request.setDiscount(new BigDecimal("10"));
        request.setQuantity(50);
        request.setUnit("500g");
        request.setIsAvailable(Boolean.TRUE);
        return request;
    }

    @Test
    void getProducts_contract_returnsArrayShape() throws Exception {
        when(productService.getAllProducts(0, 100)).thenReturn(java.util.List.of(sampleResponse()));

        mockMvc.perform(get("/products"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Organic Honey"))
                .andExpect(jsonPath("$[0].price").value(120))
                .andExpect(jsonPath("$[0].finalPrice").value(110))
                .andExpect(jsonPath("$[0].isAvailable").value(true));
    }

    @Test
    void createProduct_contract_returnsCreatedShapeForAdmin() throws Exception {
        when(productService.createProduct(any(ProductRequest.class))).thenReturn(sampleResponse());

        mockMvc.perform(post("/products")
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Organic Honey"))
                .andExpect(jsonPath("$.finalPrice").value(110));
    }

    @Test
    void createProduct_contract_rejectsNonAdmin() throws Exception {
        mockMvc.perform(post("/products")
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sampleRequest())))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteProduct_contract_returnsNoContentForAdmin() throws Exception {
        doNothing().when(productService).deleteProduct(1L);

        mockMvc.perform(delete("/products/1").header("X-User-Role", "ADMIN"))
                .andExpect(status().isNoContent());
    }
}
