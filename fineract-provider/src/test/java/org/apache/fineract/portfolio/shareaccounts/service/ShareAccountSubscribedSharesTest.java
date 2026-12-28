/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.portfolio.shareaccounts.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.apache.fineract.accounting.common.AccountingRuleType;
import org.apache.fineract.accounting.journalentry.service.JournalEntryWritePlatformService;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.portfolio.accounts.constants.ShareAccountApiConstants;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.paymentdetail.service.PaymentDetailWritePlatformService;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccount;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountRepositoryWrapper;
import org.apache.fineract.portfolio.shareaccounts.domain.ShareAccountTransaction;
import org.apache.fineract.portfolio.shareaccounts.serialization.ShareAccountDataSerializer;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProduct;
import org.apache.fineract.portfolio.shareproducts.domain.ShareProductRepositoryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The shares an account gives back must become available again on its share product. */
@ExtendWith(MockitoExtension.class)
class ShareAccountSubscribedSharesTest {

    private static final Long ACCOUNT_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);

    @Mock
    private ShareAccountDataSerializer accountDataSerializer;
    @Mock
    private ShareAccountRepositoryWrapper shareAccountRepository;
    @Mock
    private ShareProductRepositoryWrapper shareProductRepository;
    @Mock
    private JournalEntryWritePlatformService journalEntryWritePlatformService;
    @Mock
    private PaymentDetailWritePlatformService paymentDetailWritePlatformService;
    @Mock
    private JsonCommand command;
    @Mock
    private Client client;
    @Mock
    private Office office;

    @InjectMocks
    private ShareAccountWritePlatformServiceJpaRepositoryImpl service;

    private ShareProduct product;
    private ShareAccount account;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, DATE)));
        MonetaryCurrency currency = new MonetaryCurrency("USD", 2, 0);
        product = new ShareProduct("p", "p", null, null, currency, 100L, 100L, BigDecimal.TEN, null, null, 1L, null, null, null, true, null,
                null, null, null, AccountingRuleType.NONE);
        product.addSubscribedShares(50L);
        ShareAccountTransaction purchase = new ShareAccountTransaction(DATE, 20L, BigDecimal.TEN);
        purchase.setId(1L);
        purchase.approve();
        account = new ShareAccount(client, product, null, currency, null, "000000001", 20L, null, new HashSet<>(Set.of(purchase)), true,
                null, null, null, null, new HashSet<>(), null, DATE, null, DATE, null, null, null, null, null, null, null, null);
        account.setId(ACCOUNT_ID);
        lenient().when(client.getOffice()).thenReturn(office);
        when(shareAccountRepository.findOneInUserScope(ACCOUNT_ID)).thenReturn(account);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void undoApprovalReleasesTheSharesOfTheAccount() {
        when(accountDataSerializer.validateAndUndoApprove(command, account)).thenAnswer(invocation -> {
            account.undoApprove();
            return new HashMap<>(Map.of(ShareAccountApiConstants.charges_paramname, true));
        });

        service.undoApproveShareAccount(ACCOUNT_ID, command);

        assertEquals(30L, product.getSubscribedShares());
        verify(shareProductRepository).save(product);
    }

    @Test
    void closingReleasesTheSharesOfTheAccount() {
        when(accountDataSerializer.validateAndClose(command, account)).thenAnswer(invocation -> {
            ShareAccountTransaction redemption = ShareAccountTransaction.createRedeemTransaction(DATE, 20L, BigDecimal.TEN);
            redemption.setId(2L);
            account.addAdditionalPurchasedShares(redemption);
            return new HashMap<>(Map.of(ShareAccountApiConstants.requestedshares_paramname, redemption));
        });

        service.closeShareAccount(ACCOUNT_ID, command);

        assertEquals(30L, product.getSubscribedShares());
        verify(shareProductRepository).save(product);
        verify(journalEntryWritePlatformService).createJournalEntriesForShares(any());
    }
}
