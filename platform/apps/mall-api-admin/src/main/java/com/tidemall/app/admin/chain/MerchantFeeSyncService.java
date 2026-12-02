package com.tidemall.app.admin.chain;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.generated.Uint16;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.EthSendTransaction;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.protocol.http.HttpService;
import org.web3j.tx.RawTransactionManager;

import java.math.BigInteger;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Publishes merchant-specific commission rates to the payment router.
 *
 * <p>The signer key is only read from the environment (never persisted or logged), and should be
 * a dedicated fee-admin account in production. When synchronization is disabled, merchant rates
 * cannot be changed because the on-chain fee would no longer match the payment intent snapshot.
 */
@Service
public class MerchantFeeSyncService {

    private static final BigInteger GAS_LIMIT = BigInteger.valueOf(250_000L);
    private static final long RECEIPT_TIMEOUT_MS = 30_000L;

    private final boolean enabled;
    private final String privateKey;
    private final String rpcUrl;
    private final long chainId;
    private final String routerAddress;

    public MerchantFeeSyncService(
            @Value("${tidemall.payment.fee-sync.enabled:false}") boolean enabled,
            @Value("${tidemall.payment.fee-sync.private-key:}") String privateKey,
            @Value("${tidemall.payment.rpc-url:}") String rpcUrl,
            @Value("${tidemall.payment.chain-id:97}") long chainId,
            @Value("${tidemall.payment.router-address:0x0000000000000000000000000000000000000000}")
            String routerAddress) {
        this.enabled = enabled;
        this.privateKey = privateKey == null ? "" : privateKey.trim();
        this.rpcUrl = rpcUrl == null ? "" : rpcUrl.trim();
        this.chainId = chainId;
        this.routerAddress = routerAddress;
    }

    public boolean isEnabled() {
        return enabled && !privateKey.isEmpty() && !rpcUrl.isEmpty();
    }

    public String routerAddress() {
        return routerAddress;
    }

    public long chainId() {
        return chainId;
    }

    public void setMerchantFee(String merchantAddress, int feeBps) {
        if (!enabled) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "chain fee synchronization is disabled; set PAYMENT_FEE_SYNC_ENABLED and a signer key");
        }
        if (privateKey.isEmpty() || rpcUrl.isEmpty()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "chain fee synchronization is not configured");
        }
        if (merchantAddress == null || merchantAddress.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchant payout address is required");
        }

        Web3j web3j = Web3j.build(new HttpService(rpcUrl));
        try {
            Credentials credentials = Credentials.create(stripHexPrefix(privateKey));
            Function function = new Function(
                    "setMerchantFeeBps",
                    List.of(new Address(merchantAddress), new Uint16(feeBps)),
                    Collections.emptyList());
            String data = FunctionEncoder.encode(function);
            RawTransactionManager txManager = new RawTransactionManager(web3j, credentials, chainId);
            BigInteger gasPrice = web3j.ethGasPrice().send().getGasPrice();
            EthSendTransaction response = txManager.sendTransaction(
                    gasPrice, GAS_LIMIT, routerAddress, data, BigInteger.ZERO);
            if (response.hasError()) {
                throw new BizException(CommonErrorCode.INTERNAL,
                        "failed to publish merchant fee: " + response.getError().getMessage());
            }
            awaitReceipt(web3j, response.getTransactionHash());
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(CommonErrorCode.INTERNAL,
                    "failed to publish merchant fee to chain: " + ex.getMessage());
        } finally {
            web3j.shutdown();
        }
    }

    private void awaitReceipt(Web3j web3j, String txHash) throws Exception {
        long deadline = System.currentTimeMillis() + RECEIPT_TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            Optional<TransactionReceipt> receipt = web3j.ethGetTransactionReceipt(txHash)
                    .send()
                    .getTransactionReceipt();
            if (receipt.isPresent()) {
                if (!receipt.get().isStatusOK()) {
                    throw new BizException(CommonErrorCode.INTERNAL,
                            "merchant fee transaction reverted: " + txHash);
                }
                return;
            }
            Thread.sleep(500L);
        }
        throw new BizException(CommonErrorCode.INTERNAL,
                "timed out waiting for merchant fee transaction: " + txHash);
    }

    private static String stripHexPrefix(String value) {
        return value.startsWith("0x") || value.startsWith("0X") ? value.substring(2) : value;
    }
}
