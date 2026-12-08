package com.pulseledger.expensetracker.ui.sheets;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.pulseledger.expensetracker.R;
import com.pulseledger.expensetracker.data.local.PayeeRuleEntity;
import com.pulseledger.expensetracker.model.ExpenseCategory;
import com.pulseledger.expensetracker.ui.MainViewModel;
import com.pulseledger.expensetracker.ui.views.CategoryIconHelper;

import java.util.ArrayList;
import java.util.List;

public class PayeeRulesBottomSheet extends BottomSheetDialogFragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.sheet_payee_rules, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        MainViewModel viewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        RecyclerView rv = view.findViewById(R.id.rv_payee_rules);
        TextView tvEmpty = view.findViewById(R.id.tv_rules_empty);

        RulesAdapter adapter = new RulesAdapter(rule -> {
            viewModel.getRepository().deletePayeeRule(rule.normalizedPayeeKey);
            Toast.makeText(requireContext(), "Removed rule for " + rule.customPayeeName, Toast.LENGTH_SHORT).show();
        });
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        viewModel.getPayeeRules().observe(getViewLifecycleOwner(), rules -> {
            List<PayeeRuleEntity> safe = rules != null ? rules : new ArrayList<>();
            adapter.submit(safe);
            rv.setVisibility(safe.isEmpty() ? View.GONE : View.VISIBLE);
            tvEmpty.setVisibility(safe.isEmpty() ? View.VISIBLE : View.GONE);
        });
    }

    private static class RulesAdapter extends RecyclerView.Adapter<RulesAdapter.VH> {
        interface OnDelete { void onDelete(@NonNull PayeeRuleEntity rule); }

        private final List<PayeeRuleEntity> items = new ArrayList<>();
        private final OnDelete onDelete;

        RulesAdapter(OnDelete onDelete) {
            this.onDelete = onDelete;
        }

        void submit(List<PayeeRuleEntity> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_payee_rule, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int pos) {
            PayeeRuleEntity r = items.get(pos);
            ExpenseCategory cat = ExpenseCategory.fromId(r.categoryId);
            CategoryIconHelper.applyBadge(h.ivIcon, cat);
            h.tvPayee.setText(r.customPayeeName);
            String detail = cat.displayName + " • " + r.intentLabel
                    + (r.markAsFriendOrRelative ? " • Friend" : "");
            h.tvDetail.setText(detail);
            h.btnDelete.setOnClickListener(v -> onDelete.onDelete(r));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final ImageView ivIcon;
            final TextView tvPayee;
            final TextView tvDetail;
            final View btnDelete;

            VH(@NonNull View v) {
                super(v);
                ivIcon = v.findViewById(R.id.iv_rule_icon);
                tvPayee = v.findViewById(R.id.tv_rule_payee);
                tvDetail = v.findViewById(R.id.tv_rule_detail);
                btnDelete = v.findViewById(R.id.btn_delete_rule);
            }
        }
    }
}
