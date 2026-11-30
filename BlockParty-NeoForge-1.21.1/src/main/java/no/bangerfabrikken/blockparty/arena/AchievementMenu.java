package no.bangerfabrikken.blockparty.arena;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import java.util.*;

final class AchievementMenu extends ChestMenu {
    private final SimpleContainer contents;
    private final ServerPlayer viewer;
    private final AchievementManager.Category category;
    private final boolean root;
    private final int page;
    private final Map<Integer, AchievementManager.Category> categorySlots = new HashMap<>();

    AchievementMenu(int id, Inventory inv, ServerPlayer viewer) {
        this(id,inv,viewer,null,true,0,new SimpleContainer(45));
    }
    private AchievementMenu(int id,Inventory inv,ServerPlayer viewer,AchievementManager.Category category,boolean root,int page,SimpleContainer c){
        super(MenuType.GENERIC_9x5,id,inv,c,5);
        this.contents=c;this.viewer=viewer;this.category=category;this.root=root;this.page=page;
        render();
    }
    private ItemStack named(net.minecraft.world.item.Item item,String name,ChatFormatting color,List<Component> lore){
        ItemStack s=new ItemStack(item);
        s.set(DataComponents.CUSTOM_NAME,Component.literal(name).withStyle(color,ChatFormatting.BOLD));
        if(!lore.isEmpty())s.set(DataComponents.LORE,new ItemLore(lore));
        return s;
    }
    private void render(){
        contents.clearContent();
        if(root){
            contents.setItem(11,named(Items.LIME_CONCRETE,"Fullført",ChatFormatting.GREEN,
                    List.of(Component.literal(AchievementManager.count(viewer,AchievementManager.Category.COMPLETED)+" achievements").withStyle(ChatFormatting.GRAY))));
            contents.setItem(22,named(Items.ORANGE_CONCRETE,"Pågående",ChatFormatting.GOLD,
                    List.of(Component.literal(AchievementManager.count(viewer,AchievementManager.Category.IN_PROGRESS)+" achievements").withStyle(ChatFormatting.GRAY))));
            contents.setItem(33,named(Items.RED_CONCRETE,"Ikke påbegynt",ChatFormatting.RED,
                    List.of(Component.literal(AchievementManager.count(viewer,AchievementManager.Category.LOCKED)+" achievements").withStyle(ChatFormatting.GRAY))));
            contents.setItem(4,named(Items.ENCHANTED_BOOK,"ACHIEVEMENTS",ChatFormatting.YELLOW,
                    List.of(Component.literal("Dine prestasjoner i BlockParty").withStyle(ChatFormatting.GRAY))));
            categorySlots.put(11,AchievementManager.Category.COMPLETED);
            categorySlots.put(22,AchievementManager.Category.IN_PROGRESS);
            categorySlots.put(33,AchievementManager.Category.LOCKED);
        } else {
            List<AchievementManager.Entry> list=AchievementManager.entries(viewer,category);
            int[] slots={9,10,11,12,13,14,15,16,17,18,19,20,21,22,23,24,25,26,27,28,29,30,31,32,33,34,35};
            int start=page*slots.length;
            for(int i=start;i<list.size()&&i<start+slots.length;i++){
                AchievementManager.Entry e=list.get(i);
                AchievementManager.Achievement a=e.achievement();
                ChatFormatting color=category==AchievementManager.Category.COMPLETED?ChatFormatting.GREEN:
                        category==AchievementManager.Category.IN_PROGRESS?ChatFormatting.GOLD:ChatFormatting.RED;
                net.minecraft.world.item.Item block=category==AchievementManager.Category.COMPLETED?Items.LIME_CONCRETE:
                        category==AchievementManager.Category.IN_PROGRESS?Items.ORANGE_CONCRETE:Items.RED_CONCRETE;
                List<Component> lore=new ArrayList<>();
                lore.add(Component.literal(a.description()).withStyle(ChatFormatting.GRAY));
                if(category==AchievementManager.Category.COMPLETED){
                    lore.add(Component.literal("Fullført: "+AchievementManager.completedAt(e.completedAt())).withStyle(ChatFormatting.GREEN));
                }else if(category==AchievementManager.Category.IN_PROGRESS){
                    lore.add(Component.literal("Fremgang: "+e.progress()+"/"+a.target()).withStyle(ChatFormatting.YELLOW));
                    lore.add(Component.literal("Gjenstår: "+Math.max(0,a.target()-e.progress())).withStyle(ChatFormatting.GRAY));
                }else lore.add(Component.literal("Ikke påbegynt ennå").withStyle(ChatFormatting.GRAY));
                contents.setItem(slots[i],named(block,a.title(),color,lore));
            }
            contents.setItem(36,named(Items.ARROW,"Tilbake",ChatFormatting.YELLOW,List.of()));
            if(page>0) contents.setItem(40,named(Items.ARROW,"Forrige side",ChatFormatting.YELLOW,List.of()));
            if(start+slots.length<list.size()) contents.setItem(44,named(Items.ARROW,"Neste side",ChatFormatting.YELLOW,List.of()));
            contents.setItem(4,named(Items.BOOK,"ACHIEVEMENTS",ChatFormatting.YELLOW,
                    List.of(Component.literal(list.size()+" totalt • Side "+(page+1)).withStyle(ChatFormatting.GRAY))));
        }
    }
    @Override public void clicked(int slot,int button,ClickType type,Player player){
        if(!(player instanceof ServerPlayer p)||type!=ClickType.PICKUP||button!=0)return;
        if(root){
            AchievementManager.Category selected=categorySlots.get(slot);
            if(selected!=null)p.openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id,inv,pl)->new AchievementMenu(id,inv,(ServerPlayer)pl,selected,false,0,new SimpleContainer(45)),
                    Component.literal("Achievements")));
        }else if(slot==36){
            p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,pl)->new AchievementMenu(id,inv,(ServerPlayer)pl),
                    Component.literal("Achievements")));
        }else if(slot==40 && page>0){
            p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,pl)->new AchievementMenu(id,inv,(ServerPlayer)pl,category,false,page-1,new SimpleContainer(45)),
                    Component.literal("Achievements")));
        }else if(slot==44 && (page+1)*27<AchievementManager.entries(viewer,category).size()){
            // Defer opening the next menu until the current container click has
            // finished processing. Opening it inline can race the click response,
            // causing the client to receive a close for the newly opened GUI.
            p.getServer().execute(() -> p.openMenu(new net.minecraft.world.SimpleMenuProvider(
                    (id,inv,pl)->new AchievementMenu(id,inv,(ServerPlayer)pl,category,false,page+1,new SimpleContainer(45)),
                    Component.literal("Achievements"))));
        }
    }
}
