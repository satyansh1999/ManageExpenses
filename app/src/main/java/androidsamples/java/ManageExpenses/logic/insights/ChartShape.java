package androidsamples.java.ManageExpenses.logic.insights;

import androidx.annotation.NonNull;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * All that a chart draws, as numbers: where its scale, its places from left to right (months or
 * days) and its parts are, in pixels. A chart works it out once per change. From the one before and
 * the one after, a {@link Move} makes those in between. Pure Java.
 *
 * <p>What has the same key before and after is the same thing, and moves. Bars that are new grow
 * from the zero line, and those that go shrink to it. A new line is drawn from left to right.
 *
 * <p>An amount that stays the same is always at the same place of the scale, also while the scale
 * itself changes, and one that changes never goes too far.
 */
public final class ChartShape {
    /** An amount at the side. */
    public static final class Tick {
        @NonNull public final String label;
        private final double mValue;
        private final boolean mIsPercent;

        public Tick(double value, boolean isPercent, @NonNull String label) {
            mValue = value;
            mIsPercent = isPercent;
            this.label = label;
        }
    }

    /** A category, a type or a group: a line, or a piece of the bar at each place. */
    public static final class Part {
        @NonNull public final String key;
        public final boolean isLine;
        /** The colour of a bar, or the number of a line. */
        public final int look;

        public Part(@NonNull String key, boolean isLine, int look) {
            this.key = key;
            this.isLine = isLine;
            this.look = look;
        }

        /** Whether it is the same thing as in another shape, and moves. */
        private boolean isSame(Part other) {
            return isLine == other.isLine && key.equals(other.key);
        }
    }

    // Numbers of the whole chart
    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    /** The height of the amount 0. */
    public static final int ZERO = 2;
    /** Pixels for one of the unit, which is a hundredth or a percent. */
    public static final int UNIT = 3;
    /** From the centre of a place to that of the next. */
    public static final int SLOT = 4;
    /** Width of a bar. */
    public static final int BAR = 5;
    /** How strong the line is that bars stand on, from 0 to 1. */
    public static final int ZERO_LINE = 6;
    public static final int AVERAGE = 7;
    /** How strong the line of the average is. */
    public static final int AVERAGE_LINE = 8;
    /** How strong the percentages in the bars are. */
    public static final int PERCENTAGES = 9;
    private static final int OF_CHART = 10;

    private static final int OF_TICK = 2;
    private static final int OF_PLACE = 3;
    private static final int OF_PART = 5;
    private static final int OF_PIECE = 3;

    @NonNull public final List<Tick> ticks;
    /** The key of each place, ascending: days, or months as {@link #keyOf} counts them. */
    @NonNull public final int[] places;
    /** What lies on top comes later. */
    @NonNull public final List<Part> parts;

    private final boolean mIsPercent;
    /** The first and last place of each part. A line has nothing outside of them. */
    private final int[] mFirst;
    private final int[] mLast;
    private final double[] mNumbers;

    /** @param isPercent whether the scale has percent and not amounts */
    public ChartShape(boolean isPercent, @NonNull List<Tick> ticks, @NonNull int[] places,
                      @NonNull List<Part> parts) {
        mIsPercent = isPercent;
        this.ticks = ticks;
        this.places = places;
        this.parts = parts;
        mFirst = new int[parts.size()];
        mLast = new int[parts.size()];
        Arrays.fill(mLast, places.length - 1);
        mNumbers = new double[OF_CHART + OF_TICK * ticks.size() + OF_PLACE * places.length
            + parts.size() * (OF_PART + OF_PIECE * places.length)];
    }

    /** The same, to change some of its numbers. */
    @NonNull
    public ChartShape copy() {
        ChartShape copy = emptyCopy();
        System.arraycopy(mNumbers, 0, copy.mNumbers, 0, mNumbers.length);
        return copy;
    }

    private ChartShape emptyCopy() {
        ChartShape copy = new ChartShape(mIsPercent, ticks, places, parts);
        System.arraycopy(mFirst, 0, copy.mFirst, 0, mFirst.length);
        System.arraycopy(mLast, 0, copy.mLast, 0, mLast.length);
        return copy;
    }

    /** A number for each month, one more for the next, and never 0. */
    public static int keyOf(@NonNull YearMonth month) {
        return month.getYear() * 12 + month.getMonthValue();
    }

    /** @return the index of a place, below 0 if it is not there */
    public int indexOf(int place) {
        return Arrays.binarySearch(places, place);
    }

    /** The same for a line, which can be shorter than the chart. */
    private int indexOf(int part, int place) {
        int index = indexOf(place);
        return index < mFirst[part] || index > mLast[part] ? -1 : index;
    }

    // The numbers

    public double get(int which) {
        return mNumbers[which];
    }

    public void set(int which, double value) {
        mNumbers[which] = value;
    }

    private int tick(int tick) {
        return OF_CHART + OF_TICK * tick;
    }

    public double tickY(int tick) {
        return mNumbers[tick(tick)];
    }

    /** From 0 to 1. */
    public double tickStrength(int tick) {
        return mNumbers[tick(tick) + 1];
    }

    public void setTick(int tick, double y, double strength) {
        mNumbers[tick(tick)] = y;
        mNumbers[tick(tick) + 1] = strength;
    }

    private int xAt(int place) {
        return OF_CHART + OF_TICK * ticks.size() + OF_PLACE * place;
    }

    /** The centre of a place. */
    public double x(int place) {
        return mNumbers[xAt(place)];
    }

    /** From 0 to 1: how much the bars of a place stand out. */
    public double strengthAt(int place) {
        return mNumbers[xAt(place) + 1];
    }

    /** From 0 to 1: how strong the mark behind a place is. */
    public double mark(int place) {
        return mNumbers[xAt(place) + 2];
    }

    public void setX(int place, double x) {
        mNumbers[xAt(place)] = x;
    }

    public void setLook(int place, double strength, double mark) {
        mNumbers[xAt(place) + 1] = strength;
        mNumbers[xAt(place) + 2] = mark;
    }

    private int part(int part) {
        return xAt(places.length) + part * (OF_PART + OF_PIECE * places.length);
    }

    /** From 0 to 1: how much a part stands out. */
    public double strength(int part) {
        return mNumbers[part(part)];
    }

    public void setStrength(int part, double strength) {
        mNumbers[part(part)] = strength;
    }

    /** How far to the right a line is drawn. */
    public double reach(int part) {
        return mNumbers[part(part) + 1];
    }

    /** From 0 to 1: how much of the number at the end of a line, and of its dot, is there. */
    public double numberStrength(int part) {
        return mNumbers[part(part) + 2];
    }

    public double numberX(int part) {
        return mNumbers[part(part) + 3];
    }

    public double numberY(int part) {
        return mNumbers[part(part) + 4];
    }

    /**
     * @param last index of the last place that it has
     * @param numberX centre of the number at its end
     */
    public void setLine(int part, int last, double reach, double numberX, double numberY) {
        mLast[part] = last;
        setLine(part, reach, 1, numberX, numberY);
    }

    private void setLine(int part, double reach, double number, double numberX, double numberY) {
        int at = part(part);
        mNumbers[at + 1] = reach;
        mNumbers[at + 2] = number;
        mNumbers[at + 3] = numberX;
        mNumbers[at + 4] = numberY;
    }

    public int firstOf(int part) {
        return mFirst[part];
    }

    public int lastOf(int part) {
        return mLast[part];
    }

    private int piece(int part, int place) {
        return part(part) + OF_PART + OF_PIECE * place;
    }

    /** The end of a piece of a bar that is nearer to the zero line. */
    public double start(int part, int place) {
        return mNumbers[piece(part, place)];
    }

    /** The other end, or the height of a line. */
    public double end(int part, int place) {
        return mNumbers[piece(part, place) + 1];
    }

    /** From 0 to 1: how round that end is. */
    public double round(int part, int place) {
        return mNumbers[piece(part, place) + 2];
    }

    public void setPiece(int part, int place, double start, double end, double round) {
        int at = piece(part, place);
        mNumbers[at] = start;
        mNumbers[at + 1] = end;
        mNumbers[at + 2] = round;
    }

    /** Whether nothing would move. */
    public boolean isSame(@NonNull ChartShape other) {
        if (mIsPercent != other.mIsPercent || ticks.size() != other.ticks.size()
            || parts.size() != other.parts.size() || !Arrays.equals(places, other.places)
            || !Arrays.equals(mLast, other.mLast)
            || !Arrays.equals(mNumbers, other.mNumbers)) return false;
        for (int i = 0; i < ticks.size(); i++) {
            if (!ticks.get(i).label.equals(other.ticks.get(i).label)) return false;
        }
        for (int i = 0; i < parts.size(); i++) {
            if (!parts.get(i).isSame(other.parts.get(i))
                || parts.get(i).look != other.parts.get(i).look) return false;
        }
        return true;
    }

    // From one to another

    /** All shapes between two. */
    public static final class Move {
        private final ChartShape mFrom;
        private final ChartShape mTo;
        private final ChartShape mNow;

        private Move(ChartShape from, ChartShape to) {
            mFrom = from;
            mTo = to;
            mNow = from.emptyCopy();
        }

        /**
         * @param part 0 at the start, 1 at the end
         * @return always the same object, so that a frame needs no memory. Its last parts are those of
         *     the shape at the end, in the same order
         */
        @NonNull
        public ChartShape at(double part) {
            double[] from = mFrom.mNumbers;
            double[] to = mTo.mNumbers;
            double[] now = mNow.mNumbers;
            for (int i = 0; i < now.length; i++) now[i] = from[i] + (to[i] - from[i]) * part;
            return mNow;
        }
    }

    /** Bars grow from the zero line and lines from the left. The scale is already there. */
    @NonNull
    public Move growing() {
        ChartShape from = copy();
        for (int part = 0; part < parts.size(); part++) {
            if (parts.get(part).isLine) {
                from.setLine(part, get(LEFT), 0, numberX(part), numberY(part));
                continue;
            }
            for (int place = 0; place < places.length; place++) {
                from.setPiece(part, place, get(ZERO), get(ZERO), round(part, place));
            }
        }
        return new Move(from, this);
    }

    /** From this one, which may itself be on its way to another. */
    @NonNull
    public Move to(@NonNull ChartShape target) {
        return new Joined(this, target).move();
    }

    /** Where an amount is that has this height on the scale of another shape. */
    private double sameAmount(double y, ChartShape other) {
        if (mIsPercent != other.mIsPercent) return y;
        return get(ZERO) - (other.get(ZERO) - y) / other.get(UNIT) * get(UNIT);
    }

    /** Two shapes with everything that is in either of them, so that each number has its other. */
    private static final class Joined {
        private final ChartShape mNow;
        private final ChartShape mTarget;
        private final int[] mPlaces;
        /** Key of a place that both have, or -1. The others are as far from it as they always are. */
        private final int mShared;
        /** Of the parts and ticks that go, their index in the present shape. */
        private final List<Integer> mGoing = new ArrayList<>();
        private final List<Integer> mGoingTicks = new ArrayList<>();
        private ChartShape mFrom;
        private ChartShape mTo;

        Joined(ChartShape now, ChartShape target) {
            mNow = now;
            mTarget = target;
            int shared = -1;
            for (int place : target.places) if (shared < 0 && now.indexOf(place) >= 0) shared = place;
            mShared = shared;
            mPlaces = IntStream.concat(
                Arrays.stream(now.places), Arrays.stream(target.places)).sorted().distinct().toArray();
        }

        Move move() {
            List<Tick> ticks = new ArrayList<>();
            for (int i = 0; i < mNow.ticks.size(); i++) {
                if (indexOf(mNow.ticks.get(i), mTarget) >= 0 || mNow.tickStrength(i) < 0.01) continue;
                mGoingTicks.add(i);
                ticks.add(mNow.ticks.get(i));
            }
            ticks.addAll(mTarget.ticks);
            List<Part> parts = new ArrayList<>();
            for (int i = 0; i < mNow.parts.size(); i++) {
                Part part = mNow.parts.get(i);
                boolean stays = false;
                for (Part other : mTarget.parts) stays |= part.isSame(other) && canMove(part);
                if (stays || !isSeen(i)) continue;
                mGoing.add(i);
                // Never again the same as another one: in another time it is a line of its own.
                parts.add(canMove(part) ? part : new Part(part.key + "~", true, part.look));
            }
            parts.addAll(mTarget.parts);
            mFrom = new ChartShape(mTarget.mIsPercent, ticks, mPlaces, parts);
            mTo = new ChartShape(mTarget.mIsPercent, ticks, mPlaces, parts);
            joinChart();
            joinTicks();
            joinPlaces();
            for (int i = 0; i < mGoing.size(); i++) {
                if (parts.get(i).isLine) lineGoes(i, mGoing.get(i));
                else barGoes(i, mGoing.get(i));
            }
            for (int i = 0; i < mTarget.parts.size(); i++) {
                int before = -1;
                for (int j = 0; j < mNow.parts.size(); j++) {
                    if (mNow.parts.get(j).isSame(mTarget.parts.get(i))) before = j;
                }
                int part = mGoing.size() + i;
                if (!parts.get(part).isLine) barMoves(part, before, i);
                else lineMoves(part, canMove(parts.get(part)) ? before : -1, i);
            }
            return new Move(mFrom, mTo);
        }

        /** A line without a place in common with the one before is another line. */
        private boolean canMove(Part part) {
            return !part.isLine || mShared >= 0;
        }

        private boolean isSeen(int part) {
            if (mNow.parts.get(part).isLine) return mNow.strength(part) > 0.01;
            for (int i = 0; i < mNow.places.length; i++) {
                if (Math.abs(mNow.end(part, i) - mNow.start(part, i)) > 0.5) return true;
            }
            return false;
        }

        private static int indexOf(Tick tick, ChartShape shape) {
            for (int i = 0; i < shape.ticks.size(); i++) {
                if (shape.ticks.get(i).label.equals(tick.label)) return i;
            }
            return -1;
        }

        private void joinChart() {
            for (int i = 0; i < OF_CHART; i++) {
                mFrom.set(i, mNow.get(i));
                mTo.set(i, mTarget.get(i));
            }
            if (mNow.get(AVERAGE_LINE) == 0) {
                mFrom.set(AVERAGE, mNow.sameAmount(mTarget.get(AVERAGE), mTarget));
            }
            if (mTarget.get(AVERAGE_LINE) == 0) {
                mTo.set(AVERAGE, mTarget.sameAmount(mNow.get(AVERAGE), mNow));
            }
        }

        private void joinTicks() {
            for (int i = 0; i < mGoingTicks.size(); i++) {
                int before = mGoingTicks.get(i);
                mFrom.setTick(i, mNow.tickY(before), mNow.tickStrength(before));
                mTo.setTick(i, tickY(mNow, before, mTarget), 0);
            }
            for (int i = 0; i < mTarget.ticks.size(); i++) {
                int before = indexOf(mTarget.ticks.get(i), mNow);
                int tick = mGoingTicks.size() + i;
                if (before >= 0) mFrom.setTick(tick, mNow.tickY(before), mNow.tickStrength(before));
                else mFrom.setTick(tick, tickY(mTarget, i, mNow), 0);
                mTo.setTick(tick, mTarget.tickY(i), mTarget.tickStrength(i));
            }
        }

        private void joinPlaces() {
            for (int i = 0; i < mPlaces.length; i++) {
                mFrom.setX(i, x(mNow, mTarget, mPlaces[i]));
                mTo.setX(i, x(mTarget, mNow, mPlaces[i]));
                int now = mNow.indexOf(mPlaces[i]);
                int then = mTarget.indexOf(mPlaces[i]);
                if (then < 0) mTo.setLook(i, mNow.strengthAt(now), 0);
                else mTo.setLook(i, mTarget.strengthAt(then), mTarget.mark(then));
                if (now < 0) mFrom.setLook(i, mTarget.strengthAt(then), mTarget.mark(then));
                else mFrom.setLook(i, mNow.strengthAt(now), mNow.mark(now));
            }
        }

        /** Where a tick of one shape is on the scale of the other, or as it is if that has none. */
        private static double tickY(ChartShape shape, int tick, ChartShape other) {
            Tick what = shape.ticks.get(tick);
            return what.mIsPercent == other.mIsPercent
                ? other.get(ZERO) - other.get(UNIT) * what.mValue : shape.tickY(tick);
        }

        private double x(ChartShape shape, ChartShape other, int place) {
            int index = shape.indexOf(place);
            if (index >= 0) return shape.x(index);
            if (mShared < 0) return other.x(other.indexOf(place));
            return shape.x(shape.indexOf(mShared)) + (place - mShared) * shape.get(SLOT);
        }

        private void barGoes(int part, int before) {
            mFrom.setStrength(part, mNow.strength(before));
            mTo.setStrength(part, mNow.strength(before));
            for (int i = 0; i < mPlaces.length; i++) {
                takeBar(mFrom, mNow, part, before, i, 1);
                takeBar(mTo, mTarget, part, -1, i, 1);
            }
        }

        private void barMoves(int part, int before, int target) {
            mFrom.setStrength(part, before < 0 ? mTarget.strength(target) : mNow.strength(before));
            mTo.setStrength(part, mTarget.strength(target));
            for (int i = 0; i < mPlaces.length; i++) {
                int place = mTarget.indexOf(mPlaces[i]);
                takeBar(mTo, mTarget, part, target, i, 1);
                takeBar(mFrom, mNow, part, before, i, place < 0 ? 1 : mTarget.round(target, place));
            }
        }

        /** On the zero line if the shape does not have it. */
        private void takeBar(ChartShape into, ChartShape from, int part, int own, int place,
                             double round) {
            int index = own < 0 ? -1 : from.indexOf(mPlaces[place]);
            if (index < 0) into.setPiece(part, place, from.get(ZERO), from.get(ZERO), round);
            else into.setPiece(
                part, place, from.start(own, index), from.end(own, index), from.round(own, index));
        }

        private void lineGoes(int part, int before) {
            mFrom.setStrength(part, mNow.strength(before));
            int first = join(mNow.places[mNow.firstOf(before)]);
            int last = join(mNow.places[mNow.lastOf(before)]);
            setPlaces(part, first, last);
            mFrom.setLine(part, mNow.reach(before), mNow.numberStrength(before),
                mNow.numberX(before), mNow.numberY(before));
            mTo.setLine(part, mNow.reach(before) + mTo.x(last) - mFrom.x(last), 0,
                mNow.numberX(before), mNow.numberY(before));
            for (int i = first; i <= last; i++) {
                double y = mNow.end(before, mNow.indexOf(mPlaces[i]));
                mFrom.setPiece(part, i, y, y, 0);
                mTo.setPiece(part, i, y, mTarget.sameAmount(y, mNow), 0);
            }
        }

        private void lineMoves(int part, int before, int target) {
            boolean isNew = before < 0;
            mFrom.setStrength(part, isNew ? mTarget.strength(target) : mNow.strength(before));
            mTo.setStrength(part, mTarget.strength(target));
            int first = mTarget.places[mTarget.firstOf(target)];
            int last = mTarget.places[mTarget.lastOf(target)];
            if (!isNew) {
                first = Math.min(first, mNow.places[mNow.firstOf(before)]);
                last = Math.max(last, mNow.places[mNow.lastOf(before)]);
            }
            setPlaces(part, join(first), join(last));
            mTo.setLine(part, mTarget.reach(target), 1, mTarget.numberX(target),
                mTarget.numberY(target));
            if (isNew) {
                mFrom.setLine(part, mNow.get(LEFT), 0, mTarget.numberX(target), mTarget.numberY(target));
            } else {
                // What it gets at its end is drawn on from there.
                double reach = mNow.places[mNow.lastOf(before)] == last ? mNow.reach(before)
                    : Math.min(mNow.reach(before), mNow.x(mNow.lastOf(before)));
                mFrom.setLine(part, reach, mNow.numberStrength(before), mNow.numberX(before),
                    mNow.numberY(before));
            }
            for (int i = join(first); i <= join(last); i++) {
                int now = isNew ? -1 : mNow.indexOf(before, mPlaces[i]);
                int then = mTarget.indexOf(target, mPlaces[i]);
                // A place that only one of them shows has its amount all the same.
                double from = now >= 0 ? mNow.end(before, now)
                    : mNow.sameAmount(mTarget.end(target, then), mTarget);
                double to = then >= 0 ? mTarget.end(target, then) : mTarget.sameAmount(from, mNow);
                mFrom.setPiece(part, i, from, from, 0);
                mTo.setPiece(part, i, to, to, 0);
            }
        }

        private int join(int place) {
            return Arrays.binarySearch(mPlaces, place);
        }

        private void setPlaces(int part, int first, int last) {
            for (ChartShape shape : new ChartShape[] {mFrom, mTo}) {
                shape.mFirst[part] = first;
                shape.mLast[part] = last;
            }
        }
    }
}
