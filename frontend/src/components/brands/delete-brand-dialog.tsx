"use client";

import { AlertTriangle, Loader2 } from "lucide-react";
import { toast } from "sonner";
import { useDeleteBrandMutation, type Brand } from "@/services/brand.service";
import { getApiErrorMessage } from "@/services/error-handler";

import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Button } from "@/components/ui/button";

interface DeleteBrandDialogProps {
  brand: Brand | null;
  open: boolean;
  onOpenChange: (open: boolean) => void;
  onSuccess?: () => void;
}

export function DeleteBrandDialog({
  brand,
  open,
  onOpenChange,
  onSuccess,
}: DeleteBrandDialogProps) {
  const [deleteBrand, { isLoading }] = useDeleteBrandMutation();

  const handleDelete = async () => {
    if (!brand) return;
    try {
      await deleteBrand(brand.id).unwrap();
      toast.success(`Brand "${brand.name}" deleted successfully!`);
      onOpenChange(false);
      if (onSuccess) onSuccess();
    } catch (err) {
      toast.error("Failed to delete brand", {
        description: getApiErrorMessage(err),
      });
    }
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <div className="flex items-center gap-3 text-destructive">
            <div className="flex size-10 items-center justify-center rounded-full bg-destructive/10">
              <AlertTriangle className="size-5" />
            </div>
            <div>
              <DialogTitle>Delete Brand</DialogTitle>
              <DialogDescription className="mt-1">
                Are you sure you want to delete brand{" "}
                <span className="font-semibold text-foreground">
                  {brand?.name} {brand?.code ? `(${brand.code})` : ""}
                </span>
                ?
              </DialogDescription>
            </div>
          </div>
        </DialogHeader>

        <p className="text-sm text-muted-foreground">
          This action will permanently delete this brand master. Existing items linked to this brand will remain intact.
        </p>

        <DialogFooter className="gap-2 sm:gap-0 pt-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => onOpenChange(false)}
            disabled={isLoading}
          >
            Cancel
          </Button>
          <Button
            type="button"
            variant="destructive"
            size="sm"
            onClick={handleDelete}
            disabled={isLoading}
          >
            {isLoading && <Loader2 className="mr-1.5 size-3.5 animate-spin" />}
            Delete Brand
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

