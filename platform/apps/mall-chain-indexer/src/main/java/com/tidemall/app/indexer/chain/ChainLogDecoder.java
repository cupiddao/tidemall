package com.tidemall.app.indexer.chain;

import com.tidemall.payment.api.PaymentApi;
import org.springframework.stereotype.Component;
import org.web3j.crypto.Hash;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Component
public class ChainLogDecoder {

    public static final String ORDER_PAID_TOPIC = Hash.sha3String(
            "OrderPaid(bytes32,address,address,uint256,uint256)").toLowerCase(Locale.ROOT);
    public static final String RELEASED_TOPIC = Hash.sha3String(
            "Released(bytes32,address,uint256)").toLowerCase(Locale.ROOT);
    public static final String ORDER_REFUNDED_TOPIC = Hash.sha3String(
            "OrderRefunded(bytes32,address,uint256)").toLowerCase(Locale.ROOT);
    public static final String WITHDRAWN_TOPIC = Hash.sha3String(
            "Withdrawn(address,address,uint256)").toLowerCase(Locale.ROOT);

    public Optional<PaymentApi.ChainEventCommand> decode(long chainId, ChainRpc.ChainLog log, int confirmations) {
        if (log.topics().isEmpty()) {
            return Optional.empty();
        }
        String topic0 = log.topics().getFirst().toLowerCase(Locale.ROOT);
        if (ORDER_PAID_TOPIC.equals(topic0)) {
            return Optional.of(orderPaid(chainId, log, confirmations));
        }
        if (RELEASED_TOPIC.equals(topic0)) {
            return Optional.of(released(chainId, log, confirmations));
        }
        if (ORDER_REFUNDED_TOPIC.equals(topic0)) {
            return Optional.of(refunded(chainId, log, confirmations));
        }
        if (WITHDRAWN_TOPIC.equals(topic0)) {
            return Optional.of(withdrawn(chainId, log, confirmations));
        }
        return Optional.empty();
    }

    private static PaymentApi.ChainEventCommand orderPaid(long chainId, ChainRpc.ChainLog log, int confirmations) {
        require(log.topics().size() >= 4, "OrderPaid topics");
        String orderKey = log.topics().get(1);
        String payer = topicAddress(log.topics().get(2));
        String merchant = topicAddress(log.topics().get(3));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("payer", payer);
        payload.put("merchant", merchant);
        payload.put("amount", word(log.data(), 0).toString());
        payload.put("fee", word(log.data(), 1).toString());
        return new PaymentApi.ChainEventCommand(chainId, log.blockNumber(), log.blockHash(), log.txHash(),
                log.logIndex(), log.address(), "OrderPaid", orderKey, payload, confirmations);
    }

    private static PaymentApi.ChainEventCommand released(long chainId, ChainRpc.ChainLog log, int confirmations) {
        require(log.topics().size() >= 3, "Released topics");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchant", topicAddress(log.topics().get(2)));
        payload.put("amount", word(log.data(), 0).toString());
        return new PaymentApi.ChainEventCommand(chainId, log.blockNumber(), log.blockHash(), log.txHash(),
                log.logIndex(), log.address(), "Released", log.topics().get(1), payload, confirmations);
    }

    private static PaymentApi.ChainEventCommand refunded(long chainId, ChainRpc.ChainLog log, int confirmations) {
        require(log.topics().size() >= 3, "OrderRefunded topics");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("payer", topicAddress(log.topics().get(2)));
        payload.put("amount", word(log.data(), 0).toString());
        return new PaymentApi.ChainEventCommand(chainId, log.blockNumber(), log.blockHash(), log.txHash(),
                log.logIndex(), log.address(), "OrderRefunded", log.topics().get(1), payload, confirmations);
    }

    private static PaymentApi.ChainEventCommand withdrawn(long chainId, ChainRpc.ChainLog log, int confirmations) {
        require(log.topics().size() >= 3, "Withdrawn topics");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("merchant", topicAddress(log.topics().get(1)));
        payload.put("to", topicAddress(log.topics().get(2)));
        payload.put("amount", word(log.data(), 0).toString());
        return new PaymentApi.ChainEventCommand(chainId, log.blockNumber(), log.blockHash(), log.txHash(),
                log.logIndex(), log.address(), "Withdrawn", null, payload, confirmations);
    }

    private static String topicAddress(String topic) {        String hex = strip(topic);
        require(hex.length() >= 40, "address topic");
        return "0x" + hex.substring(hex.length() - 40).toLowerCase(Locale.ROOT);
    }

    private static BigInteger word(String data, int index) {
        String hex = strip(data);
        int start = index * 64;
        require(hex.length() >= start + 64, "event data word " + index);
        return new BigInteger(hex.substring(start, start + 64), 16);
    }

    private static String strip(String value) {
        require(value != null, "hex value");
        return value.startsWith("0x") ? value.substring(2) : value;
    }

    private static void require(boolean condition, String label) {
        if (!condition) {
            throw new IllegalArgumentException("malformed " + label);
        }
    }
}
