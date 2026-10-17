package com.exchangedemo.stream;

import com.exchangedemo.account.Dtos.AccountResetEvent;
import com.exchangedemo.account.Dtos.TradeExecutedEvent;
import com.exchangedemo.agent.AgentDtos.AgentDecisionEvent;
import com.exchangedemo.market.MarketDataService;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pushes live data to browsers over Server-Sent Events: quote snapshots every tick, plus trades, account resets
 * and agent decisions as they happen. SSE is one-way, works through proxies and needs no client library.
 */
@Service
public class StreamService {

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final MarketDataService market;

    public StreamService(MarketDataService market) {
        this.market = market;
    }

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
        emitter.onError(e -> emitters.remove(emitter));
        emitters.add(emitter);
        send(emitter, "quotes", market.quotes());
        return emitter;
    }

    @Scheduled(fixedRateString = "${exchange.market.tick-millis:1000}", initialDelay = 2000)
    public void broadcastQuotes() {
        if (!emitters.isEmpty()) {
            broadcast("quotes", market.quotes());
        }
    }

    @EventListener
    public void onTrade(TradeExecutedEvent e) {
        broadcast("trade", e.trade());
    }

    @EventListener
    public void onReset(AccountResetEvent e) {
        broadcast("account-reset", e);
    }

    @EventListener
    public void onDecision(AgentDecisionEvent e) {
        broadcast("decision", e.decision());
    }

    private void broadcast(String name, Object data) {
        for (SseEmitter emitter : emitters) {
            send(emitter, name, data);
        }
    }

    private void send(SseEmitter emitter, String name, Object data) {
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event().name(name).data(data));
            }
        } catch (IOException | IllegalStateException ex) {
            emitters.remove(emitter);
        }
    }
}
