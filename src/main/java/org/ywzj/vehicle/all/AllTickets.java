package org.ywzj.vehicle.all;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.TicketType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.ywzj.vehicle.YwzjVehicle;

public class AllTickets {

    private static final DeferredRegister<TicketType> TICKETS = DeferredRegister.create(Registries.TICKET_TYPE, YwzjVehicle.MOD_ID);
    // 弹药每刻续期，停止飞行后立即释放附近区块，不写入存档。
    public static final DeferredHolder<TicketType, TicketType> AMMO = TICKETS.register("ammo", () ->
            new TicketType(5, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE));

    public static void register(IEventBus eventBus) {
        TICKETS.register(eventBus);
    }
}
