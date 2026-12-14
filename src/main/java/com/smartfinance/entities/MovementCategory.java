package com.smartfinance.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.smartfinance.entities.pk.MovementCategoryPK;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

@Entity
@Table(name = "tb_movement_category")
public class MovementCategory implements Serializable {

    @EmbeddedId
    private MovementCategoryPK id;

    @Column(precision = 19, scale = 2)
    private BigDecimal amount;

    public MovementCategory() {
    }

    public MovementCategory(Movement movement, Category category, BigDecimal amount) {
        this.id = new MovementCategoryPK();
        this.id.setMovement(movement);
        this.id.setCategory(category);
        this.amount = amount;
    }
    @JsonIgnore
    public Movement getMovement() {
        return id.getMovement();
    }

    public void setMovement(Movement movement) {
        id.setMovement(movement);
    }

    public Category getCategory() {
        return id.getCategory();
    }

    public void setCategory(Category category) {
        id.setCategory(category);
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) return false;
        MovementCategory that = (MovementCategory) o;
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

}
