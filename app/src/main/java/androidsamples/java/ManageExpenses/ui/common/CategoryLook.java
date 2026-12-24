package androidsamples.java.ManageExpenses.ui.common;

import android.content.Context;

import androidx.annotation.ColorInt;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import androidsamples.java.ManageExpenses.R;

/**
 * The icons and colours that a category or a type can have. The database stores the {@code key}:
 * never change or remove one, only add new ones. The order is the order of the pickers.
 *
 * <p>The categories that every new database starts with:
 * <pre>
 * Food           food           orange      Health         health         red
 * Groceries      groceries      green       Entertainment  entertainment  purple
 * Travel         travel         cyan        Education      education      indigo
 * Rent           home           brown       Investment     investment     teal
 * Bills          bills          amber       Gifts          gift           pink
 * Shopping       shopping       blue        Other          other          grey
 * </pre>
 * And the types: Need blue, Want orange, Savings/Investment teal.
 */
public final class CategoryLook {
    private CategoryLook() {}

    public enum Icon {
        FOOD("food", R.drawable.ic_cat_food, R.string.icon_food),
        GROCERIES("groceries", R.drawable.ic_cat_groceries, R.string.icon_groceries),
        TRAVEL("travel", R.drawable.ic_cat_travel, R.string.icon_travel),
        HOME("home", R.drawable.ic_cat_home, R.string.icon_home),
        BILLS("bills", R.drawable.ic_cat_bills, R.string.icon_bills),
        SHOPPING("shopping", R.drawable.ic_cat_shopping, R.string.icon_shopping),
        HEALTH("health", R.drawable.ic_cat_health, R.string.icon_health),
        ENTERTAINMENT("entertainment", R.drawable.ic_cat_entertainment, R.string.icon_entertainment),
        EDUCATION("education", R.drawable.ic_cat_education, R.string.icon_education),
        INVESTMENT("investment", R.drawable.ic_cat_investment, R.string.icon_investment),
        GIFT("gift", R.drawable.ic_cat_gift, R.string.icon_gift),
        OTHER("other", R.drawable.ic_cat_other, R.string.icon_other),
        CAFE("cafe", R.drawable.ic_cat_cafe, R.string.icon_cafe),
        BAR("bar", R.drawable.ic_cat_bar, R.string.icon_bar),
        CAR("car", R.drawable.ic_cat_car, R.string.icon_car),
        FUEL("fuel", R.drawable.ic_cat_fuel, R.string.icon_fuel),
        TRAIN("train", R.drawable.ic_cat_train, R.string.icon_train),
        BUS("bus", R.drawable.ic_cat_bus, R.string.icon_bus),
        TAXI("taxi", R.drawable.ic_cat_taxi, R.string.icon_taxi),
        HOTEL("hotel", R.drawable.ic_cat_hotel, R.string.icon_hotel),
        BEACH("beach", R.drawable.ic_cat_beach, R.string.icon_beach),
        FITNESS("fitness", R.drawable.ic_cat_fitness, R.string.icon_fitness),
        MEDICINE("medicine", R.drawable.ic_cat_medicine, R.string.icon_medicine),
        PET("pet", R.drawable.ic_cat_pet, R.string.icon_pet),
        CHILD("child", R.drawable.ic_cat_child, R.string.icon_child),
        PHONE("phone", R.drawable.ic_cat_phone, R.string.icon_phone),
        INTERNET("internet", R.drawable.ic_cat_internet, R.string.icon_internet),
        POWER("power", R.drawable.ic_cat_power, R.string.icon_power),
        WATER("water", R.drawable.ic_cat_water, R.string.icon_water),
        REPAIR("repair", R.drawable.ic_cat_repair, R.string.icon_repair),
        FURNITURE("furniture", R.drawable.ic_cat_furniture, R.string.icon_furniture),
        CLOTHES("clothes", R.drawable.ic_cat_clothes, R.string.icon_clothes),
        BEAUTY("beauty", R.drawable.ic_cat_beauty, R.string.icon_beauty),
        LAUNDRY("laundry", R.drawable.ic_cat_laundry, R.string.icon_laundry),
        BOOK("book", R.drawable.ic_cat_book, R.string.icon_book),
        MUSIC("music", R.drawable.ic_cat_music, R.string.icon_music),
        GAMES("games", R.drawable.ic_cat_games, R.string.icon_games),
        COMPUTER("computer", R.drawable.ic_cat_computer, R.string.icon_computer),
        WORK("work", R.drawable.ic_cat_work, R.string.icon_work),
        CHARITY("charity", R.drawable.ic_cat_charity, R.string.icon_charity),
        BANK("bank", R.drawable.ic_cat_bank, R.string.icon_bank),
        CARD("card", R.drawable.ic_cat_card, R.string.icon_card),
        SAVINGS("savings", R.drawable.ic_cat_savings, R.string.icon_savings),
        INSURANCE("insurance", R.drawable.ic_cat_insurance, R.string.icon_insurance),
        STAR("star", R.drawable.ic_cat_star, R.string.icon_star);

        @NonNull public final String key;
        @DrawableRes public final int drawable;
        /** Names the picture, for TalkBack in the picker. */
        @StringRes public final int label;

        Icon(@NonNull String key, @DrawableRes int drawable, @StringRes int label) {
            this.key = key;
            this.drawable = drawable;
            this.label = label;
        }

        /** {@link #OTHER} if the key is missing or comes from a newer version of the app. */
        @NonNull
        public static Icon of(@Nullable String key) {
            for (Icon icon : values()) if (icon.key.equals(key)) return icon;
            return OTHER;
        }
    }

    public enum Colour {
        RED("red", R.color.category_red, R.string.colour_red),
        ORANGE("orange", R.color.category_orange, R.string.colour_orange),
        AMBER("amber", R.color.category_amber, R.string.colour_amber),
        GREEN("green", R.color.category_green, R.string.colour_green),
        TEAL("teal", R.color.category_teal, R.string.colour_teal),
        CYAN("cyan", R.color.category_cyan, R.string.colour_cyan),
        BLUE("blue", R.color.category_blue, R.string.colour_blue),
        INDIGO("indigo", R.color.category_indigo, R.string.colour_indigo),
        PURPLE("purple", R.color.category_purple, R.string.colour_purple),
        PINK("pink", R.color.category_pink, R.string.colour_pink),
        BROWN("brown", R.color.category_brown, R.string.colour_brown),
        GREY("grey", R.color.category_grey, R.string.colour_grey);

        @NonNull public final String key;
        @ColorRes private final int mColour;
        /** Names the colour, for TalkBack in the picker. */
        @StringRes public final int label;

        Colour(@NonNull String key, @ColorRes int colour, @StringRes int label) {
            this.key = key;
            mColour = colour;
            this.label = label;
        }

        /**
         * The shade for light or dark mode, whichever {@code context} is in. Stands out on every
         * surface, as an icon or a bar of a chart, but is too weak for text.
         */
        @ColorInt
        public int in(@NonNull Context context) {
            return context.getColor(mColour);
        }

        /** {@link #GREY} if the key is missing or comes from a newer version of the app. */
        @NonNull
        public static Colour of(@Nullable String key) {
            for (Colour colour : values()) if (colour.key.equals(key)) return colour;
            return GREY;
        }
    }
}
