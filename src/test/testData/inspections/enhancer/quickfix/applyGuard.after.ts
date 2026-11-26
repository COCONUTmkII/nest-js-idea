import { CanActivate, Controller, ExecutionContext, UseGuards } from '@nestjs/common';

export class AuthGuard implements CanActivate {
    canActivate(context: ExecutionContext): boolean {
        return true;
    }
}

@UseGuards(AuthGuard)
@Controller()
export class UsersController {
}
