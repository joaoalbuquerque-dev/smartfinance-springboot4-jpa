package com.smartfinance.services;

import com.smartfinance.dto.PaymentRequestDTO;
import com.smartfinance.dto.PaymentResponseDTO;
import com.smartfinance.entities.*;
import com.smartfinance.entities.enums.InstallmentStatus;
import com.smartfinance.entities.enums.TransactionType;
import com.smartfinance.repositories.AccountRepository;
import com.smartfinance.repositories.InstallmentRepository;
import com.smartfinance.repositories.PaymentRepository;
import com.smartfinance.services.exceptions.DataBaseException;
import com.smartfinance.services.exceptions.InvalidPaymentException;
import com.smartfinance.services.exceptions.ResourceNotFoundExcepetion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class PaymentService {

    @Autowired
    PaymentRepository repository;
    @Autowired
    InstallmentRepository installmentRepository;
    @Autowired
    AccountRepository accountRepository;
    @Autowired
    UserService userService;

    @Transactional(readOnly = true)
    public List<PaymentResponseDTO> findAll() {
        User user = userService.authenticated();
        return repository.findByInstallment_Movement_Account_User_Id(user.getId()).stream()
                .map(PaymentResponseDTO::new)
                .toList();
    }

    @Transactional(readOnly = true)
    public PaymentResponseDTO findById(Long id) {
        return new PaymentResponseDTO(findEntityById(id));
    }

    @Transactional
    public PaymentResponseDTO insert(PaymentRequestDTO dto) {
        User user = userService.authenticated();
        if (dto == null) {
            throw new InvalidPaymentException("Payment cannot be null");
        }

        Installment installment = installmentRepository.findByIdAndMovement_Account_User_Id(dto.installmentId(), user.getId())
                .orElseThrow(()-> new ResourceNotFoundExcepetion(dto.installmentId()));

        Payment payment = new Payment();

                if (installment.getStatus() == InstallmentStatus.PAID) {
                    throw new InvalidPaymentException("Installment is already paid");
                }
                payment.setInstallment(installment);

                Account account = installment.getMovement().getAccount();
                if (installment.getMovement().getTransactionType() == TransactionType.EXPENSE) {
                        account.setBalance(account.getBalance().subtract(installment.getAmount()));
                } else if (installment.getMovement().getTransactionType() == TransactionType.INCOME) {
                    account.setBalance(account.getBalance().add(installment.getAmount()));
                }
                accountRepository.save(account);
                installment.setStatus(InstallmentStatus.PAID);
                payment.setPaidAt(Instant.now());
                installmentRepository.save(installment);

        return new PaymentResponseDTO(repository.save(payment));
    }

    @Transactional
    public void delete(Long id) {
        Payment payment = findEntityById(id);
        Installment installment = payment.getInstallment();
        installment.setPayment(null);
        reversePaymentBalance(installment);
        installment.setStatus(InstallmentStatus.PENDING);
        try {
            repository.deleteById(id);
        } catch (DataIntegrityViolationException e) {
            throw new DataBaseException(e.getMessage());
        }
    }

    private void reversePaymentBalance(Installment installment) {
        Movement movement = installment.getMovement();
        Account account = movement.getAccount();
        if (installment.getStatus() == InstallmentStatus.PAID) {
            if (movement.getTransactionType() == TransactionType.EXPENSE) {
                account.setBalance(account.getBalance().add(installment.getAmount()));
            } else if (movement.getTransactionType() == TransactionType.INCOME) {
                account.setBalance(account.getBalance().subtract(installment.getAmount()));
            }
        }
        accountRepository.save(account);
    }

    private Payment findEntityById(Long id) {
    User user = userService.authenticated();
    return repository.findByIdAndInstallment_Movement_Account_User_Id(id, user.getId())
            .orElseThrow(()->new ResourceNotFoundExcepetion(id));
    }


}
